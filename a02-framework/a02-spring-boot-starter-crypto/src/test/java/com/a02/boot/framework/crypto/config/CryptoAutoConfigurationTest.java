package com.a02.boot.framework.crypto.config;

import com.a02.boot.framework.crypto.core.CryptoKeyUtils;
import com.a02.boot.framework.crypto.core.HybridGcmCipher;
import com.a02.boot.framework.crypto.key.CryptoKeyProvider;
import com.a02.boot.framework.crypto.replay.ReplayProtectionStore;
import com.a02.boot.framework.crypto.web.CryptoExceptionHandler;
import com.a02.boot.framework.crypto.web.CryptoRequestBodyAdvice;
import com.a02.boot.framework.crypto.web.CryptoResponseBodyAdvice;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;

import java.security.KeyPair;
import java.security.PrivateKey;
import java.security.PublicKey;

import static org.assertj.core.api.Assertions.assertThat;

class CryptoAutoConfigurationTest {

    private static KeyPair serverKeyPair;
    private static KeyPair clientKeyPair;

    private final WebApplicationContextRunner webRunner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    JacksonAutoConfiguration.class,
                    CryptoAutoConfiguration.class
            ));

    private final ApplicationContextRunner nonWebRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    JacksonAutoConfiguration.class,
                    CryptoAutoConfiguration.class
            ));

    @BeforeAll
    static void setUpKeys() {
        serverKeyPair = CryptoKeyUtils.generateRsaKeyPair(2048);
        clientKeyPair = CryptoKeyUtils.generateRsaKeyPair(2048);
    }

    @Test
    void disabledByDefaultWithoutAffectingStartup() {
        webRunner.run(context -> {
            assertThat(context).doesNotHaveBean(HybridGcmCipher.class);
            assertThat(context).doesNotHaveBean(CryptoKeyProvider.class);
            assertThat(context).doesNotHaveBean(CryptoRequestBodyAdvice.class);
            assertThat(context).doesNotHaveBean(CryptoResponseBodyAdvice.class);
            assertThat(context).doesNotHaveBean(CryptoExceptionHandler.class);
        });
    }

    @Test
    void registersAllBeansInServletWebContextWhenEnabled() {
        webRunner
                .withPropertyValues(
                        "a02.crypto.enabled=true",
                        "a02.crypto.server-private-key=" + CryptoKeyUtils.encodeKeyToBase64(serverKeyPair.getPrivate()),
                        "a02.crypto.client-public-key=" + CryptoKeyUtils.encodeKeyToBase64(clientKeyPair.getPublic())
                )
                .run(context -> {
                    assertThat(context).hasSingleBean(HybridGcmCipher.class);
                    assertThat(context).hasSingleBean(CryptoKeyProvider.class);
                    assertThat(context).hasSingleBean(ReplayProtectionStore.class);
                    assertThat(context).hasSingleBean(CryptoRequestBodyAdvice.class);
                    assertThat(context).hasSingleBean(CryptoResponseBodyAdvice.class);
                    assertThat(context).hasSingleBean(CryptoExceptionHandler.class);
                });
    }

    @Test
    void skipsWebAdviceBeansInNonWebContext() {
        nonWebRunner
                .withPropertyValues(
                        "a02.crypto.enabled=true",
                        "a02.crypto.server-private-key=" + CryptoKeyUtils.encodeKeyToBase64(serverKeyPair.getPrivate())
                )
                .run(context -> {
                    assertThat(context).hasSingleBean(HybridGcmCipher.class);
                    assertThat(context).hasSingleBean(CryptoKeyProvider.class);
                    assertThat(context).hasSingleBean(ReplayProtectionStore.class);
                    assertThat(context).doesNotHaveBean(CryptoRequestBodyAdvice.class);
                    assertThat(context).doesNotHaveBean(CryptoResponseBodyAdvice.class);
                    assertThat(context).doesNotHaveBean(CryptoExceptionHandler.class);
                });
    }

    @Test
    void allowsCustomKeyProviderAndReplayStoreOverride() {
        CryptoKeyProvider customProvider = new CryptoKeyProvider() {
            @Override
            public PrivateKey resolveServerPrivateKey(String keyId) {
                return serverKeyPair.getPrivate();
            }

            @Override
            public PublicKey resolveClientPublicKey(String keyId) {
                return clientKeyPair.getPublic();
            }
        };
        ReplayProtectionStore customStore = (nonce, expiresAt) -> true;

        webRunner
                .withPropertyValues("a02.crypto.enabled=true")
                .withBean(CryptoKeyProvider.class, () -> customProvider)
                .withBean(ReplayProtectionStore.class, () -> customStore)
                .run(context -> {
                    assertThat(context.getBean(CryptoKeyProvider.class)).isSameAs(customProvider);
                    assertThat(context.getBean(ReplayProtectionStore.class)).isSameAs(customStore);
                });
    }

    @Test
    void failsFastOnInvalidConfiguration() {
        webRunner
                .withPropertyValues(
                        "a02.crypto.enabled=true",
                        "a02.crypto.max-payload-bytes=0"
                )
                .run(context -> assertThat(context).hasFailed());

        webRunner
                .withPropertyValues(
                        "a02.crypto.enabled=true",
                        "a02.crypto.replay.enabled=true",
                        "a02.crypto.replay.timestamp-window=0s"
                )
                .run(context -> assertThat(context).hasFailed());
    }
}
