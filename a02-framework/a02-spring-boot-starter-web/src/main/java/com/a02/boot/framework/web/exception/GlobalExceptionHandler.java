package com.a02.boot.framework.web.exception;

import com.a02.boot.framework.common.domain.ApiResponse;
import com.a02.boot.framework.common.enums.ResponseEnum;
import com.a02.boot.framework.core.exception.BizException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.ElementKind;
import jakarta.validation.Path;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import org.springframework.validation.BindException;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.Arrays;
import java.util.Map;
import java.util.stream.Stream;

/**
 * 全局异常处理类
 */
@Slf4j
@Order(10)
@RestControllerAdvice
public class GlobalExceptionHandler {


    /**
     * 处理参数验证异常
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ApiResponse<Map<String, String>> handleValidationException(
            MethodArgumentNotValidException ex) {
        String message = validationMessage(ex.getBindingResult(), "参数校验失败");
        log.warn("参数校验异常: {}", message);
        return ApiResponse.failed(ResponseEnum.BAD_REQUEST.getCode(), message);
    }

    /**
     * 处理请求参数绑定异常
     */
    @ExceptionHandler(BindException.class)
    public ApiResponse<Map<String, String>> handleBindException(BindException ex) {
        String message = validationMessage(ex.getBindingResult(), "参数绑定失败");
        log.warn("参数绑定异常: {}", message);
        return ApiResponse.failed(ResponseEnum.BAD_REQUEST.getCode(), message);
    }

    /**
     * 类上使用 @Validated 时，控制器方法由 AOP 校验。仅将本次请求的查询和路径参数错误归为 400。
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ApiResponse<Void> handleConstraintViolation(ConstraintViolationException ex, HandlerMethod handler) {
        var violations = ex.getConstraintViolations();
        if (!CollectionUtils.isEmpty(violations)
                && violations.stream().allMatch(v -> isRequestParameter(v, handler))) {
            log.warn("请求参数校验失败: {}", handler.getMethod().getName());
            return ApiResponse.failed(ResponseEnum.BAD_REQUEST);
        }
        return handleRuntimeException(ex);
    }

    private static boolean isRequestParameter(ConstraintViolation<?> violation, HandlerMethod handler) {
        // 服务层可能抛出同一种异常，不能只看路径中是否有 PARAMETER。
        if (handler == null || violation.getRootBeanClass() != handler.getBeanType()) {
            return false;
        }
        var nodes = violation.getPropertyPath().iterator();
        if (!nodes.hasNext()) {
            return false;
        }
        var method = nodes.next();
        var target = handler.getMethod();
        if (method.getKind() != ElementKind.METHOD || !target.getName().equals(method.getName())
                || !Arrays.asList(target.getParameterTypes()).equals(method.as(Path.MethodNode.class).getParameterTypes())
                || !nodes.hasNext()) {
            return false;
        }
        var argument = nodes.next();
        if (argument.getKind() != ElementKind.PARAMETER) {
            return false;
        }
        int index = argument.as(Path.ParameterNode.class).getParameterIndex();
        if (index < 0 || index >= target.getParameterCount()) {
            return false;
        }
        var param = handler.getMethodParameters()[index];
        return param.hasParameterAnnotation(RequestParam.class) || param.hasParameterAnnotation(PathVariable.class);
    }

    /**
     * 处理业务异常
     */
    @ExceptionHandler(BizException.class)
    public ApiResponse<Void> handleBizException(BizException ex) {
        log.warn("业务异常: {}", ex.getMessage());
        return ApiResponse.failed(ex.getCode(), ex.getMessage());
    }


    /**
     * 处理运行时异常
     */
    @ExceptionHandler(RuntimeException.class)
    public ApiResponse<Void> handleRuntimeException(RuntimeException ex) {
        log.warn("运行时异常: {}", ex.getMessage());
        return ApiResponse.failed(ResponseEnum.INTERNAL_SERVER_ERROR);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ApiResponse<Void> handleNoResourceFoundException(NoResourceFoundException ex) {
        log.warn("资源未找到: {}", ex.getMessage());
        return ApiResponse.failed(ResponseEnum.NOT_FOUND);
    }

    /**
     * 处理非法参数异常
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ApiResponse<Void> handleIllegalArgumentException(IllegalArgumentException ex) {
        log.warn("非法参数异常: {}", ex.getMessage());
        return ApiResponse.failed(ResponseEnum.BAD_REQUEST.getCode(), ex.getMessage());
    }

    /**
     * 处理其他未知异常
     */
    @ExceptionHandler(Exception.class)
    public ApiResponse<Void> handleGenericException(Exception ex) {
        log.error("系统异常: {}", ex.getMessage(), ex);
        return ApiResponse.failed(ResponseEnum.INTERNAL_SERVER_ERROR);
    }

    private static String validationMessage(BindingResult result, String fallback) {
        return Stream.concat(result.getFieldErrors().stream(), result.getGlobalErrors().stream())
                .map(ObjectError::getDefaultMessage)
                .filter(StringUtils::hasText)
                .findFirst()
                .orElse(fallback);
    }
}
