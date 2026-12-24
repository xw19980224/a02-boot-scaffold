package com.a02.boot.framework.crypto.web;

import com.a02.boot.framework.crypto.annotation.ApiCrypto;
import com.a02.boot.framework.crypto.config.CryptoProperties;
import com.a02.boot.framework.crypto.core.CryptoErrorCode;
import com.a02.boot.framework.crypto.core.CryptoException;
import com.a02.boot.framework.crypto.core.HybridGcmCipher;
import com.a02.boot.framework.crypto.key.CryptoKeyProvider;
import com.a02.boot.framework.crypto.model.CryptoPayload;
import com.a02.boot.framework.crypto.replay.ReplayProtectionStore;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Type;
import java.security.PrivateKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * 请求体 HYBRID_GCM 自动解密增强。
 *
 * <p>在 Spring MVC 反序列化 {@code @RequestBody} 之前完成以下安全步骤：</p>
 * <ol>
 *     <li>有界读取请求体（受 {@code a02.crypto.max-payload-bytes} 限制，防止超大密文 OOM）；</li>
 *     <li>校验加密信封结构与算法标识，默认拒绝明文请求（防止降级攻击）；</li>
 *     <li>启用防重放时校验时间戳窗口与 nonce 格式；</li>
 *     <li>解析服务端私钥并执行 RSA-OAEP-SHA256 + AES-GCM 解密与 AAD 完整性认证；</li>
 *     <li>AEAD 认证通过后再原子登记 nonce，避免未认证伪造请求污染防重放缓存；</li>
 *     <li>返回更新了 {@code Content-Length} 的明文流，无缝兼容后续 Jackson 反序列化与 {@code @Valid} 校验。</li>
 * </ol>
 */
@RestControllerAdvice
public class CryptoRequestBodyAdvice extends RequestBodyAdviceAdapter {

    private static final int MAX_NONCE_LENGTH = 128;

    private final HybridGcmCipher cipher;
    private final CryptoKeyProvider keyProvider;
    private final ReplayProtectionStore replayProtectionStore;
    private final ObjectMapper objectMapper;
    private final CryptoProperties properties;
    private final Clock clock;

    public CryptoRequestBodyAdvice(HybridGcmCipher cipher,
                                   CryptoKeyProvider keyProvider,
                                   ReplayProtectionStore replayProtectionStore,
                                   ObjectMapper objectMapper,
                                   CryptoProperties properties) {
        this(cipher, keyProvider, replayProtectionStore, objectMapper, properties, Clock.systemUTC());
    }

    CryptoRequestBodyAdvice(HybridGcmCipher cipher,
                            CryptoKeyProvider keyProvider,
                            ReplayProtectionStore replayProtectionStore,
                            ObjectMapper objectMapper,
                            CryptoProperties properties,
                            Clock clock) {
        this.cipher = cipher;
        this.keyProvider = keyProvider;
        this.replayProtectionStore = replayProtectionStore;
        this.objectMapper = objectMapper;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public boolean supports(MethodParameter methodParameter,
                            Type targetType,
                            Class<? extends HttpMessageConverter<?>> converterType) {
        ApiCrypto annotation = CryptoAnnotationResolver.resolve(methodParameter);
        return annotation != null && annotation.decryptRequest();
    }

    @Override
    public HttpInputMessage beforeBodyRead(HttpInputMessage inputMessage,
                                           MethodParameter parameter,
                                           Type targetType,
                                           Class<? extends HttpMessageConverter<?>> converterType) throws IOException {
        ApiCrypto annotation = CryptoAnnotationResolver.resolve(parameter);
        boolean allowPlaintext = properties.isAllowPlaintextRequest()
                || (annotation != null && annotation.allowPlaintextRequest());

        byte[] rawBody = readBounded(inputMessage.getBody(), properties.getMaxPayloadBytes());
        if (rawBody.length == 0) {
            throw new CryptoException(CryptoErrorCode.INVALID_PAYLOAD, "加密请求体不能为空");
        }

        JsonNode rootNode;
        try {
            rootNode = objectMapper.readTree(rawBody);
        } catch (IOException ex) {
            if (allowPlaintext) {
                return new DecryptedHttpInputMessage(inputMessage.getHeaders(), rawBody);
            }
            throw new CryptoException(CryptoErrorCode.INVALID_PAYLOAD, "请求体不是有效的 JSON 加密信封", ex);
        }

        boolean looksEncrypted = rootNode != null
                && rootNode.isObject()
                && CryptoPayload.ALGORITHM_HYBRID_GCM.equals(rootNode.path("alg").asText(null));
        if (!looksEncrypted) {
            if (allowPlaintext) {
                return new DecryptedHttpInputMessage(inputMessage.getHeaders(), rawBody);
            }
            throw new CryptoException(CryptoErrorCode.INVALID_PAYLOAD,
                    "接口要求 HYBRID_GCM 加密信封，拒绝明文或未知算法请求");
        }

        CryptoPayload payload;
        try {
            payload = objectMapper.treeToValue(rootNode, CryptoPayload.class);
        } catch (IOException ex) {
            throw new CryptoException(CryptoErrorCode.INVALID_PAYLOAD, "解析 HYBRID_GCM 加密信封失败", ex);
        }

        HybridGcmCipher.validatePayloadStructure(payload);

        boolean replayEnabled = properties.getReplay() != null && properties.getReplay().isEnabled();
        Duration timestampWindow = replayEnabled ? properties.getReplay().getTimestampWindow() : null;
        if (replayEnabled) {
            validateReplayMetadata(payload, timestampWindow);
        }

        PrivateKey serverPrivateKey = keyProvider.resolveServerPrivateKey(payload.getKeyId());
        byte[] decrypted = cipher.decrypt(payload, serverPrivateKey);

        // 在 AEAD 完整性认证通过后再登记 nonce，避免未认证伪造报文提前占满或毒化有效 nonce。
        if (replayEnabled) {
            Instant expiresAt = Instant.ofEpochMilli(payload.getTimestamp()).plus(timestampWindow);
            if (!replayProtectionStore.markIfAbsent(payload.getNonce(), expiresAt)) {
                throw new CryptoException(CryptoErrorCode.REPLAY_DETECTED,
                        "检测到重复 nonce，拒绝重放请求");
            }
        }

        return new DecryptedHttpInputMessage(inputMessage.getHeaders(), decrypted);
    }

    private void validateReplayMetadata(CryptoPayload payload, Duration window) {
        Long timestamp = payload.getTimestamp();
        if (timestamp == null) {
            throw new CryptoException(CryptoErrorCode.TIMESTAMP_EXPIRED, "缺少请求时间戳 timestamp");
        }
        long nowMillis = clock.millis();
        long skewMillis = Math.abs(nowMillis - timestamp);
        if (skewMillis > window.toMillis()) {
            throw new CryptoException(CryptoErrorCode.TIMESTAMP_EXPIRED,
                    "请求时间戳超出允许窗口，偏差 " + skewMillis + "ms");
        }

        String nonce = payload.getNonce();
        if (!StringUtils.hasText(nonce) || nonce.length() > MAX_NONCE_LENGTH || !nonce.equals(nonce.trim())) {
            throw new CryptoException(CryptoErrorCode.INVALID_PAYLOAD,
                    "请求 nonce 缺失、包含首尾空白或超过最大长度 " + MAX_NONCE_LENGTH);
        }
    }

    private static byte[] readBounded(InputStream inputStream, int maxBytes) throws IOException {
        if (inputStream == null) {
            return new byte[0];
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream(Math.min(maxBytes, 4096));
        byte[] buffer = new byte[4096];
        int total = 0;
        int read;
        while ((read = inputStream.read(buffer)) != -1) {
            total += read;
            if (total > maxBytes) {
                throw new CryptoException(CryptoErrorCode.PAYLOAD_TOO_LARGE,
                        "加密请求体超过最大允许字节数 " + maxBytes);
            }
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
    }

    private static final class DecryptedHttpInputMessage implements HttpInputMessage {

        private final HttpHeaders headers;
        private final byte[] body;

        private DecryptedHttpInputMessage(HttpHeaders originalHeaders, byte[] body) {
            this.headers = new HttpHeaders();
            if (originalHeaders != null) {
                this.headers.putAll(originalHeaders);
            }
            this.headers.remove(HttpHeaders.TRANSFER_ENCODING);
            this.headers.setContentLength(body.length);
            if (this.headers.getContentType() == null) {
                this.headers.setContentType(MediaType.APPLICATION_JSON);
            }
            this.body = body;
        }

        @Override
        public InputStream getBody() {
            return new ByteArrayInputStream(body);
        }

        @Override
        public HttpHeaders getHeaders() {
            return headers;
        }
    }
}
