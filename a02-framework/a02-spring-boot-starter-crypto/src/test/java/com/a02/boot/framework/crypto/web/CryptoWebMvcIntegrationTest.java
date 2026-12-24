package com.a02.boot.framework.crypto.web;

import com.a02.boot.framework.common.domain.ApiResponse;
import com.a02.boot.framework.common.enums.ResponseEnum;
import com.a02.boot.framework.crypto.annotation.ApiCrypto;
import com.a02.boot.framework.crypto.config.CryptoProperties;
import com.a02.boot.framework.crypto.core.CryptoKeyUtils;
import com.a02.boot.framework.crypto.core.HybridGcmCipher;
import com.a02.boot.framework.crypto.key.PropertiesCryptoKeyProvider;
import com.a02.boot.framework.crypto.model.CryptoPayload;
import com.a02.boot.framework.crypto.replay.InMemoryReplayProtectionStore;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Data;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CryptoWebMvcIntegrationTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-18T10:00:00Z");

    private static KeyPair serverV1;
    private static KeyPair serverV2;
    private static KeyPair clientDefault;
    private static KeyPair clientMobile;

    private ObjectMapper objectMapper;
    private HybridGcmCipher cipher;
    private MockMvc mockMvc;

    @BeforeAll
    static void initKeys() {
        serverV1 = CryptoKeyUtils.generateRsaKeyPair(2048);
        serverV2 = CryptoKeyUtils.generateRsaKeyPair(2048);
        clientDefault = CryptoKeyUtils.generateRsaKeyPair(2048);
        clientMobile = CryptoKeyUtils.generateRsaKeyPair(2048);
    }

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        cipher = new HybridGcmCipher();

        CryptoProperties properties = new CryptoProperties();
        properties.setEnabled(true);
        properties.setMaxPayloadBytes(4096);
        properties.setDefaultServerKeyId("v2");

        CryptoProperties.ServerKeyPair kp1 = new CryptoProperties.ServerKeyPair();
        kp1.setPrivateKey(CryptoKeyUtils.encodeKeyToBase64(serverV1.getPrivate()));
        CryptoProperties.ServerKeyPair kp2 = new CryptoProperties.ServerKeyPair();
        kp2.setPrivateKey(CryptoKeyUtils.encodeKeyToBase64(serverV2.getPrivate()));
        properties.setServerKeys(new LinkedHashMap<>(Map.of("v1", kp1, "v2", kp2)));

        properties.setDefaultClientKeyId("web");
        properties.setClientKeys(new LinkedHashMap<>(Map.of(
                "web", CryptoKeyUtils.encodeKeyToBase64(clientDefault.getPublic()),
                "mobile", CryptoKeyUtils.encodeKeyToBase64(clientMobile.getPublic())
        )));

        Clock fixedClock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
        PropertiesCryptoKeyProvider keyProvider = new PropertiesCryptoKeyProvider(properties);
        InMemoryReplayProtectionStore replayStore = new InMemoryReplayProtectionStore(100, fixedClock);

        CryptoRequestBodyAdvice requestAdvice = new CryptoRequestBodyAdvice(
                cipher, keyProvider, replayStore, objectMapper, properties, fixedClock);
        CryptoResponseBodyAdvice responseAdvice = new CryptoResponseBodyAdvice(
                cipher, keyProvider, objectMapper, properties, fixedClock);

        mockMvc = MockMvcBuilders.standaloneSetup(new TestCryptoController(), new ClassLevelCryptoController())
                .setControllerAdvice(new FallbackGlobalExceptionHandler(), new CryptoExceptionHandler(), requestAdvice, responseAdvice)
                .setMessageConverters(
                        new StringHttpMessageConverter(StandardCharsets.UTF_8),
                        new MappingJackson2HttpMessageConverter(objectMapper)
                )
                .build();
    }

    @Test
    void fullRoundTripEncryptsResponseAndDecryptsRequestWithKeyRotation() throws Exception {
        byte[] requestJson = "{\"name\":\"Alice\",\"amount\":99}".getBytes(StandardCharsets.UTF_8);
        CryptoPayload encryptedReq = cipher.encrypt(
                requestJson, serverV1.getPublic(), "v1", FIXED_NOW.toEpochMilli(), "req-nonce-1");

        MvcResult result = mockMvc.perform(post("/crypto/echo")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Crypto-Client-Key-Id", "mobile")
                        .content(objectMapper.writeValueAsBytes(encryptedReq)))
                .andExpect(status().isOk())
                .andExpect(header().string(CryptoResponseBodyAdvice.HEADER_CRYPTO_ENCRYPTED, "true"))
                .andExpect(header().string(CryptoResponseBodyAdvice.HEADER_CRYPTO_ALG, CryptoPayload.ALGORITHM_HYBRID_GCM))
                .andReturn();

        CryptoPayload encryptedResp = objectMapper.readValue(
                result.getResponse().getContentAsByteArray(), CryptoPayload.class);
        assertEquals("mobile", encryptedResp.getKeyId());

        byte[] decryptedRespBytes = cipher.decrypt(encryptedResp, clientMobile.getPrivate());
        ApiResponse<OrderDto> apiResponse = objectMapper.readValue(
                decryptedRespBytes, new TypeReference<>() {});
        assertEquals(200, apiResponse.getCode());
        assertEquals("Alice", apiResponse.getData().getName());
        assertEquals(99, apiResponse.getData().getAmount());
    }

    @Test
    void supportsGetAndStringReturnTypeWithoutClassCastException() throws Exception {
        MvcResult result = mockMvc.perform(get("/crypto/ping"))
                .andExpect(status().isOk())
                .andExpect(header().string(CryptoResponseBodyAdvice.HEADER_CRYPTO_ENCRYPTED, "true"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andReturn();

        CryptoPayload encryptedResp = objectMapper.readValue(
                result.getResponse().getContentAsByteArray(), CryptoPayload.class);
        String plaintext = new String(cipher.decrypt(encryptedResp, clientDefault.getPrivate()), StandardCharsets.UTF_8);
        assertEquals("pong-ok", plaintext);
    }

    @Test
    void classLevelAnnotationAllowsMethodLevelOptOut() throws Exception {
        mockMvc.perform(get("/crypto-class/public"))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist(CryptoResponseBodyAdvice.HEADER_CRYPTO_ENCRYPTED))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value("open"));
    }

    @Test
    void rejectsPlaintextByDefaultAndAllowsOnlyWhenExplicitlyEnabled() throws Exception {
        String plainJson = "{\"name\":\"Bob\",\"amount\":10}";

        // 默认拒绝明文（由 CryptoExceptionHandler 返回 400，而非被 @Order(10) 兜底成 500）
        mockMvc.perform(post("/crypto/echo")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(plainJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("加密请求格式无效"));

        // 显式开启 allowPlaintextRequest 的接口允许明文透传
        mockMvc.perform(post("/crypto/compat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(plainJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.name").value("Bob"));

        // 即使开启 allowPlaintextRequest，伪造的 HYBRID_GCM 信封也不得降级为明文
        String badEnvelope = "{\"alg\":\"HYBRID_GCM\",\"encryptedKey\":\"AA==\",\"iv\":\"AA==\",\"ciphertext\":\"AA==\"}";
        mockMvc.perform(post("/crypto/compat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(badEnvelope))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void rejectsReplayAndPreventsUnauthenticatedNoncePoisoning() throws Exception {
        byte[] requestJson = "{\"name\":\"Carol\",\"amount\":50}".getBytes(StandardCharsets.UTF_8);
        CryptoPayload valid = cipher.encrypt(
                requestJson, serverV2.getPublic(), "v2", FIXED_NOW.toEpochMilli(), "shared-nonce");

        // 攻击者先用同一 nonce + 篡改密文发起请求 -> 认证失败，不得占用该 nonce
        byte[] rawCt = Base64.getDecoder().decode(valid.getCiphertext());
        rawCt[0] ^= 0x5A;
        CryptoPayload forged = CryptoPayload.builder()
                .alg(valid.getAlg())
                .keyId(valid.getKeyId())
                .encryptedKey(valid.getEncryptedKey())
                .iv(valid.getIv())
                .ciphertext(Base64.getEncoder().encodeToString(rawCt))
                .timestamp(valid.getTimestamp())
                .nonce(valid.getNonce())
                .build();

        mockMvc.perform(post("/crypto/echo")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(forged)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("请求解密失败"));

        // 合法请求随后到达 -> 应正常通过
        mockMvc.perform(post("/crypto/echo")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(valid)))
                .andExpect(status().isOk())
                .andExpect(header().string(CryptoResponseBodyAdvice.HEADER_CRYPTO_ENCRYPTED, "true"));

        // 再次重放同一合法请求 -> 必须拦截为 400 重放
        mockMvc.perform(post("/crypto/echo")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(valid)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("请求已被重复提交"));
    }

    @Test
    void rejectsExpiredTimestampAndOversizedPayload() throws Exception {
        long expiredTs = FIXED_NOW.minus(Duration.ofMinutes(10)).toEpochMilli();
        CryptoPayload expired = cipher.encrypt(
                "{\"name\":\"Dan\",\"amount\":1}".getBytes(StandardCharsets.UTF_8),
                serverV2.getPublic(), "v2", expiredTs, "expired-nonce");

        mockMvc.perform(post("/crypto/echo")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(expired)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("请求已过期或时间戳无效"));

        byte[] oversized = new byte[5000];
        mockMvc.perform(post("/crypto/echo")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(oversized))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("请求体大小超出限制"));
    }

    @Test
    void annotationKeyIdOverridesHeaderAndUnknownKeyIdReturns400() throws Exception {
        // 注解显式指定 keyId = "mobile"，优先于请求头中的 "web"
        MvcResult result = mockMvc.perform(get("/crypto/mobile-only")
                        .header("X-Crypto-Client-Key-Id", "web"))
                .andExpect(status().isOk())
                .andExpect(header().string(CryptoResponseBodyAdvice.HEADER_CRYPTO_ENCRYPTED, "true"))
                .andReturn();

        CryptoPayload encrypted = objectMapper.readValue(
                result.getResponse().getContentAsByteArray(), CryptoPayload.class);
        assertEquals("mobile", encrypted.getKeyId());
        byte[] decrypted = cipher.decrypt(encrypted, clientMobile.getPrivate());
        ApiResponse<String> response = objectMapper.readValue(decrypted, new TypeReference<>() {});
        assertEquals("mobile-secret", response.getData());

        // 未知客户端 keyId -> 400（不泄露内部异常）
        mockMvc.perform(get("/crypto/ping")
                        .header("X-Crypto-Client-Key-Id", "non-existent"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("不支持的密钥标识"));

        // 未知服务端 keyId -> 400
        CryptoPayload unknownServerKey = cipher.encrypt(
                "{\"name\":\"Eve\",\"amount\":2}".getBytes(StandardCharsets.UTF_8),
                serverV2.getPublic(), "v999", FIXED_NOW.toEpochMilli(), "unknown-key-nonce");
        mockMvc.perform(post("/crypto/echo")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(unknownServerKey)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("不支持的密钥标识"));
    }

    @Data
    static class OrderDto {
        private String name;
        private int amount;
    }

    @RestController
    @RequestMapping("/crypto")
    static class TestCryptoController {

        @PostMapping("/echo")
        @ApiCrypto
        public ApiResponse<OrderDto> echo(@RequestBody OrderDto dto) {
            return ApiResponse.success(dto);
        }

        @PostMapping("/compat")
        @ApiCrypto(decryptRequest = true, encryptResponse = false, allowPlaintextRequest = true)
        public ApiResponse<OrderDto> compat(@RequestBody OrderDto dto) {
            return ApiResponse.success(dto);
        }

        @GetMapping("/ping")
        @ApiCrypto(decryptRequest = false, encryptResponse = true)
        public String ping() {
            return "pong-ok";
        }

        @GetMapping("/mobile-only")
        @ApiCrypto(decryptRequest = false, encryptResponse = true, keyId = "mobile")
        public ApiResponse<String> mobileOnly() {
            return ApiResponse.success("mobile-secret");
        }
    }

    @RestController
    @RequestMapping("/crypto-class")
    @ApiCrypto
    static class ClassLevelCryptoController {

        @GetMapping("/public")
        @ApiCrypto(decryptRequest = false, encryptResponse = false)
        public ApiResponse<String> publicEndpoint() {
            return ApiResponse.success("open");
        }
    }

    /**
     * 模拟 a02-spring-boot-starter-web 中 @Order(10) 的 GlobalExceptionHandler，
     * 用于验证 CryptoExceptionHandler 优先级高于兜底 RuntimeException 处理器。
     */
    @Order(10)
    @RestControllerAdvice
    static class FallbackGlobalExceptionHandler {

        @ExceptionHandler(RuntimeException.class)
        public ApiResponse<Void> handleRuntime(RuntimeException ex) {
            return ApiResponse.failed(ResponseEnum.INTERNAL_SERVER_ERROR);
        }
    }
}
