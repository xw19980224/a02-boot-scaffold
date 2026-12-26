package com.a02.boot.framework.protection.idempotent;

import com.a02.boot.framework.common.enums.ResponseEnum;
import com.a02.boot.framework.core.exception.BizException;
import com.a02.boot.framework.core.utils.IPUtils;
import com.a02.boot.framework.protection.support.ProtectionSpelEvaluator;
import com.a02.boot.framework.protection.support.ProtectionUserResolver;
import com.a02.boot.framework.protection.support.SaTokenProtectionUserResolver;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.ui.Model;
import org.springframework.ui.ModelMap;
import org.springframework.util.StringUtils;
import org.springframework.validation.BindingResult;
import org.springframework.validation.Errors;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.io.OutputStream;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Method;
import java.security.Principal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;

/**
 * 幂等性切面（使用随机 Token 占锁 + 原子比对 Lua 释放，避免超时后误删其他请求的锁）。
 */
@Slf4j
@Aspect
public class IdempotentAspect {

    private static final int MAX_LOG_PARAM_LENGTH = 512;
    private static final int MAX_ASYNC_WRAPPERS = 16;
    private static final Set<String> SENSITIVE_KEYS = Set.of(
            "password", "pwd", "secret", "token", "credential", "authorization",
            "apikey", "api_key", "accesskey", "access_key", "privatekey", "private_key"
    );

    /**
     * 原子比对并删除幂等锁脚本，防止业务超时后误删后续请求新获取的锁。
     */
    static final DefaultRedisScript<Long> UNLOCK_SCRIPT = createUnlockScript();

    private final StringRedisTemplate stringRedisTemplate;
    private final IdempotentKeyResolver keyResolver;
    private final ObjectMapper objectMapper;
    private final ProtectionUserResolver userResolver;

    public IdempotentAspect(StringRedisTemplate stringRedisTemplate,
                            IdempotentKeyResolver keyResolver,
                            ObjectMapper objectMapper) {
        this(stringRedisTemplate, keyResolver, objectMapper, new SaTokenProtectionUserResolver());
    }

    public IdempotentAspect(StringRedisTemplate stringRedisTemplate,
                            IdempotentKeyResolver keyResolver,
                            ObjectMapper objectMapper,
                            ProtectionUserResolver userResolver) {
        this.stringRedisTemplate = Objects.requireNonNull(stringRedisTemplate, "stringRedisTemplate must not be null");
        this.keyResolver = Objects.requireNonNull(keyResolver, "keyResolver must not be null");
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
        this.userResolver = userResolver != null ? userResolver : new SaTokenProtectionUserResolver();
    }

    private static DefaultRedisScript<Long> createUnlockScript() {
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setResultType(Long.class);
        script.setScriptText("""
                if redis.call('GET', KEYS[1]) == ARGV[1] then
                    return redis.call('DEL', KEYS[1])
                end
                return 0
                """);
        return script;
    }

    @Around("@annotation(com.a02.boot.framework.protection.idempotent.Idempotent)")
    public Object around(ProceedingJoinPoint joinPoint) throws Throwable {
        Idempotent idempotent = resolveIdempotent(joinPoint);
        if (idempotent == null) {
            return joinPoint.proceed();
        }
        if (idempotent.timeout() <= 0 || idempotent.timeUnit().toMillis(idempotent.timeout()) <= 0) {
            throw new IllegalArgumentException("幂等过期时间 timeout 必须大于 0 且至少为 1 毫秒");
        }

        String key = keyResolver.resolve(joinPoint, idempotent);
        String lockToken = UUID.randomUUID().toString();

        Boolean setResult = stringRedisTemplate.opsForValue()
                .setIfAbsent(key, lockToken, idempotent.timeout(), idempotent.timeUnit());
        if (!Boolean.TRUE.equals(setResult)) {
            if (log.isWarnEnabled()) {
                logEvent(false, joinPoint, idempotent, key);
            }
            String message = StringUtils.hasText(idempotent.message()) ? idempotent.message() : "请勿重复提交";
            throw new BizException(ResponseEnum.CONFLICT.getCode(), message);
        }

        if (log.isDebugEnabled()) {
            logEvent(true, joinPoint, idempotent, key);
        }

        Object result;
        try {
            result = joinPoint.proceed();
        } catch (Throwable e) {
            releaseLockSafely(key, lockToken, e);
            throw e;
        }
        if (idempotent.releaseOnAsyncFailure() && result instanceof CompletionStage<?> stage) {
            observeFailure(stage, key, lockToken);
        }
        return result;
    }

    private void observeFailure(CompletionStage<?> stage, String key, String lockToken) {
        try {
            // 只观察结果，不替换原 Stage，也不把请求对象带到完成线程。
            stage.whenComplete((ignored, failure) -> {
                // Future.get() 和 join() 可能嵌套包装同一次取消或超时。原因不明时保留锁。
                int depth = 0;
                while (failure instanceof CompletionException || failure instanceof ExecutionException) {
                    if (++depth > MAX_ASYNC_WRAPPERS) {
                        return;
                    }
                    failure = failure.getCause();
                }
                if (failure != null && !(failure instanceof CancellationException)
                        && !(failure instanceof TimeoutException)) {
                    releaseLockSafely(key, lockToken, failure);
                }
            });
        } catch (RuntimeException ex) {
            // 自定义 Stage 可能拒绝注册回调，业务已经启动，仍应返回原结果并让锁自然过期。
            log.warn("[幂等释放] 无法监听异步结果，保留幂等锁至过期", ex);
        }
    }

    private Idempotent resolveIdempotent(ProceedingJoinPoint joinPoint) {
        Method specificMethod = ProtectionSpelEvaluator.resolveSpecificMethod(joinPoint);
        Idempotent annotation = AnnotatedElementUtils.findMergedAnnotation(specificMethod, Idempotent.class);
        if (annotation != null) {
            return annotation;
        }
        Method signatureMethod = ((MethodSignature) joinPoint.getSignature()).getMethod();
        return AnnotatedElementUtils.findMergedAnnotation(signatureMethod, Idempotent.class);
    }

    private void releaseLockSafely(String key, String lockToken, Throwable businessError) {
        try {
            Long removed = stringRedisTemplate.execute(UNLOCK_SCRIPT, Collections.singletonList(key), lockToken);
            log.debug("[幂等释放] 业务异常，按持有者 Token 删除的键数: {} | Key: {} | 异常: {}",
                    removed, key, businessError.getMessage());
        } catch (RuntimeException releaseEx) {
            log.warn("[幂等释放失败] 业务异常后释放幂等锁失败（保留原始业务异常）| Key: {} | 错误: {}", key, releaseEx.getMessage());
        }
    }

    private void logEvent(boolean allowed, ProceedingJoinPoint joinPoint, Idempotent idempotent, String key) {
        HttpServletRequest request = getRequest();
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        String method = signature.getDeclaringTypeName() + "." + signature.getName();
        String httpMethod = request != null ? request.getMethod() : "UNKNOWN";
        String uri = request != null ? request.getRequestURI() : "UNKNOWN";
        String ip = request != null ? IPUtils.getIpAddr(request) : "UNKNOWN";
        String userId = userResolver.resolveUserId();
        String params = formatParamsForLog(signature.getParameterNames(), joinPoint.getArgs());
        if (allowed) {
            log.debug("[幂等通过] URI: {} {} | 方法: {} | 用户ID: {} | IP: {} | 幂等Key: {} | 请求参数: {}",
                    httpMethod, uri, method, userId, ip, key, params);
        } else {
            log.warn("[幂等拦截] 重复请求被拦截 | URI: {} {} | 方法: {} | 用户ID: {} | IP: {} | 幂等Key: {} | 过期时间: {}{} | 请求参数: {}",
                    httpMethod, uri, method, userId, ip, key, idempotent.timeout(),
                    idempotent.timeUnit().name().toLowerCase(), params);
        }
    }

    private HttpServletRequest getRequest() {
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        return attributes != null ? attributes.getRequest() : null;
    }

    String formatParamsForLog(String[] paramNames, Object[] args) {
        if (args == null || args.length == 0) {
            return "{}";
        }
        Map<String, Object> sanitized = new LinkedHashMap<>();
        for (int i = 0; i < args.length; i++) {
            String name = (paramNames != null && i < paramNames.length && StringUtils.hasText(paramNames[i]))
                    ? paramNames[i]
                    : "arg" + i;
            if (isSensitiveKey(name)) {
                sanitized.put(name, "***");
            } else if (isIgnoredLogArg(args[i])) {
                sanitized.put(name, "<" + args[i].getClass().getSimpleName() + ">");
            } else if (args[i] instanceof MultipartFile file) {
                sanitized.put(name, "<MultipartFile:" + file.getOriginalFilename() + ">");
            } else {
                sanitized.put(name, sanitizeValue(args[i]));
            }
        }
        try {
            String json = objectMapper.writeValueAsString(sanitized);
            return json.length() > MAX_LOG_PARAM_LENGTH
                    ? json.substring(0, MAX_LOG_PARAM_LENGTH) + "...(truncated)"
                    : json;
        } catch (JsonProcessingException e) {
            return "{\"error\":\"参数序列化失败\"}";
        }
    }

    private Object sanitizeValue(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<Object, Object> copy = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                String keyStr = entry.getKey() != null ? String.valueOf(entry.getKey()) : "";
                copy.put(entry.getKey(), isSensitiveKey(keyStr) ? "***" : sanitizeValue(entry.getValue()));
            }
            return copy;
        }
        return value;
    }

    private static boolean isSensitiveKey(String name) {
        if (name == null) {
            return false;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        for (String keyword : SENSITIVE_KEYS) {
            if (lower.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isIgnoredLogArg(Object arg) {
        return arg instanceof ServletRequest
                || arg instanceof ServletResponse
                || arg instanceof HttpSession
                || arg instanceof Principal
                || arg instanceof Locale
                || arg instanceof BindingResult
                || arg instanceof Errors
                || arg instanceof Model
                || arg instanceof ModelMap
                || arg instanceof InputStream
                || arg instanceof OutputStream
                || arg instanceof Reader
                || arg instanceof Writer;
    }
}
