package com.a02.boot.framework.crypto.config;

import com.a02.boot.framework.crypto.core.HybridGcmCipher;
import com.a02.boot.framework.crypto.key.CryptoKeyProvider;
import com.a02.boot.framework.crypto.key.PropertiesCryptoKeyProvider;
import com.a02.boot.framework.crypto.replay.InMemoryReplayProtectionStore;
import com.a02.boot.framework.crypto.replay.ReplayProtectionStore;
import com.a02.boot.framework.crypto.web.CryptoExceptionHandler;
import com.a02.boot.framework.crypto.web.CryptoRequestBodyAdvice;
import com.a02.boot.framework.crypto.web.CryptoResponseBodyAdvice;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * 请求响应 HYBRID_GCM 加解密自动配置。
 *
 * <p>仅当显式配置 {@code a02.crypto.enabled=true} 时生效；所有核心组件均支持通过自定义 Bean 覆盖。</p>
 */
@AutoConfiguration(after = JacksonAutoConfiguration.class)
@EnableConfigurationProperties(CryptoProperties.class)
@ConditionalOnProperty(prefix = "a02.crypto", name = "enabled", havingValue = "true")
public class CryptoAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public HybridGcmCipher hybridGcmCipher(CryptoProperties properties) {
        validateBasicProperties(properties);
        return new HybridGcmCipher(properties.getAesKeySize());
    }

    @Bean
    @ConditionalOnMissingBean
    public CryptoKeyProvider cryptoKeyProvider(CryptoProperties properties) {
        return new PropertiesCryptoKeyProvider(properties);
    }

    @Bean
    @ConditionalOnMissingBean
    public ReplayProtectionStore replayProtectionStore(CryptoProperties properties) {
        validateBasicProperties(properties);
        CryptoProperties.Replay replay = properties.getReplay();
        int maxCacheSize = replay != null ? replay.getMaxCacheSize() : 100_000;
        return new InMemoryReplayProtectionStore(maxCacheSize);
    }

    /**
     * Servlet Web MVC 场景下注册请求解密、响应加密与异常处理器。
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnBean(ObjectMapper.class)
    static class WebMvcCryptoConfiguration {

        @Bean
        @ConditionalOnMissingBean
        public CryptoRequestBodyAdvice cryptoRequestBodyAdvice(HybridGcmCipher cipher,
                                                               CryptoKeyProvider keyProvider,
                                                               ReplayProtectionStore replayProtectionStore,
                                                               ObjectMapper objectMapper,
                                                               CryptoProperties properties) {
            validateBasicProperties(properties);
            return new CryptoRequestBodyAdvice(cipher, keyProvider, replayProtectionStore, objectMapper, properties);
        }

        @Bean
        @ConditionalOnMissingBean
        public CryptoResponseBodyAdvice cryptoResponseBodyAdvice(HybridGcmCipher cipher,
                                                                 CryptoKeyProvider keyProvider,
                                                                 ObjectMapper objectMapper,
                                                                 CryptoProperties properties) {
            return new CryptoResponseBodyAdvice(cipher, keyProvider, objectMapper, properties);
        }

        @Bean
        @ConditionalOnMissingBean
        public CryptoExceptionHandler cryptoExceptionHandler() {
            return new CryptoExceptionHandler();
        }
    }

    private static void validateBasicProperties(CryptoProperties properties) {
        if (properties.getMaxPayloadBytes() <= 0) {
            throw new IllegalArgumentException("a02.crypto.max-payload-bytes must be positive, got: "
                    + properties.getMaxPayloadBytes());
        }
        CryptoProperties.Replay replay = properties.getReplay();
        if (replay != null && replay.isEnabled()) {
            Duration window = replay.getTimestampWindow();
            if (window == null || window.isZero() || window.isNegative()) {
                throw new IllegalArgumentException(
                        "a02.crypto.replay.timestamp-window must be positive when replay protection is enabled");
            }
        }
    }
}
