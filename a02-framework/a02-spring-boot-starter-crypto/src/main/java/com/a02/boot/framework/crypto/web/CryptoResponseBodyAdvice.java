package com.a02.boot.framework.crypto.web;

import com.a02.boot.framework.crypto.annotation.ApiCrypto;
import com.a02.boot.framework.crypto.config.CryptoProperties;
import com.a02.boot.framework.crypto.core.CryptoErrorCode;
import com.a02.boot.framework.crypto.core.CryptoException;
import com.a02.boot.framework.crypto.core.HybridGcmCipher;
import com.a02.boot.framework.crypto.key.CryptoKeyProvider;
import com.a02.boot.framework.crypto.model.CryptoPayload;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.http.converter.json.AbstractJackson2HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

import java.nio.charset.StandardCharsets;
import java.security.PublicKey;
import java.time.Clock;

/**
 * 响应体 HYBRID_GCM 自动加密增强。
 *
 * <p>特点：</p>
 * <ul>
 *     <li>通过 Spring 配置好的 {@link ObjectMapper} 序列化业务对象（兼容 {@code ApiResponse} 与 {@code @Desensitize}）；</li>
 *     <li>自动适配 {@link StringHttpMessageConverter}，返回 JSON 字符串并设置 {@code application/json}，避免类型转换异常；</li>
 *     <li>仅拦截 JSON 与文本消息转换器，跳过二进制文件下载等响应，且避免对 {@link CryptoPayload} 二次加密；</li>
 *     <li>按「注解 {@code keyId} -&gt; 请求头 {@code X-Crypto-Client-Key-Id} -&gt; 默认客户端公钥」顺序解析加密公钥，
 *     并在响应头附带 {@code X-Crypto-Encrypted: true} 与 {@code X-Crypto-Alg: HYBRID_GCM}。</li>
 * </ul>
 */
@RestControllerAdvice
public class CryptoResponseBodyAdvice implements ResponseBodyAdvice<Object> {

    /** 响应头：标记响应体已加密 */
    public static final String HEADER_CRYPTO_ENCRYPTED = "X-Crypto-Encrypted";

    /** 响应头：标记加密算法 */
    public static final String HEADER_CRYPTO_ALG = "X-Crypto-Alg";

    private final HybridGcmCipher cipher;
    private final CryptoKeyProvider keyProvider;
    private final ObjectMapper objectMapper;
    private final CryptoProperties properties;
    private final Clock clock;

    public CryptoResponseBodyAdvice(HybridGcmCipher cipher,
                                    CryptoKeyProvider keyProvider,
                                    ObjectMapper objectMapper,
                                    CryptoProperties properties) {
        this(cipher, keyProvider, objectMapper, properties, Clock.systemUTC());
    }

    CryptoResponseBodyAdvice(HybridGcmCipher cipher,
                             CryptoKeyProvider keyProvider,
                             ObjectMapper objectMapper,
                             CryptoProperties properties,
                             Clock clock) {
        this.cipher = cipher;
        this.keyProvider = keyProvider;
        this.objectMapper = objectMapper;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public boolean supports(MethodParameter returnType,
                            Class<? extends HttpMessageConverter<?>> converterType) {
        ApiCrypto annotation = CryptoAnnotationResolver.resolve(returnType);
        if (annotation == null || !annotation.encryptResponse()) {
            return false;
        }
        return AbstractJackson2HttpMessageConverter.class.isAssignableFrom(converterType)
                || StringHttpMessageConverter.class.isAssignableFrom(converterType);
    }

    @Override
    public Object beforeBodyWrite(Object body,
                                  MethodParameter returnType,
                                  MediaType selectedContentType,
                                  Class<? extends HttpMessageConverter<?>> selectedConverterType,
                                  ServerHttpRequest request,
                                  ServerHttpResponse response) {
        if (body == null || body instanceof CryptoPayload) {
            return body;
        }

        ApiCrypto annotation = CryptoAnnotationResolver.resolve(returnType);
        String requestedKeyId = resolveRequestedClientKeyId(annotation, request);
        PublicKey clientPublicKey = keyProvider.resolveClientPublicKey(requestedKeyId);
        String payloadKeyId = requestedKeyId != null
                ? requestedKeyId
                : keyProvider.defaultClientKeyId().orElse(null);

        boolean isStringConverter = StringHttpMessageConverter.class.isAssignableFrom(selectedConverterType);
        byte[] plaintextBytes = serializePlaintext(body, isStringConverter);

        CryptoPayload encrypted = cipher.encrypt(
                plaintextBytes,
                clientPublicKey,
                payloadKeyId,
                clock.millis(),
                cipher.generateNonce()
        );

        response.getHeaders().set(HEADER_CRYPTO_ENCRYPTED, "true");
        response.getHeaders().set(HEADER_CRYPTO_ALG, CryptoPayload.ALGORITHM_HYBRID_GCM);

        if (isStringConverter) {
            response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
            try {
                return objectMapper.writeValueAsString(encrypted);
            } catch (JsonProcessingException ex) {
                throw new CryptoException(CryptoErrorCode.ENCRYPT_FAILED, "序列化加密响应信封失败", ex);
            }
        }
        return encrypted;
    }

    private String resolveRequestedClientKeyId(ApiCrypto annotation, ServerHttpRequest request) {
        if (annotation != null && StringUtils.hasText(annotation.keyId())) {
            return annotation.keyId().trim();
        }
        String headerName = properties.getClientKeyIdHeader();
        if (StringUtils.hasText(headerName) && request != null && request.getHeaders() != null) {
            String headerValue = request.getHeaders().getFirst(headerName);
            if (StringUtils.hasText(headerValue)) {
                return headerValue.trim();
            }
        }
        return null;
    }

    private byte[] serializePlaintext(Object body, boolean isStringConverter) {
        if (isStringConverter && body instanceof String text) {
            return text.getBytes(StandardCharsets.UTF_8);
        }
        try {
            return objectMapper.writeValueAsBytes(body);
        } catch (JsonProcessingException ex) {
            throw new CryptoException(CryptoErrorCode.ENCRYPT_FAILED, "序列化待加密响应体失败", ex);
        }
    }
}
