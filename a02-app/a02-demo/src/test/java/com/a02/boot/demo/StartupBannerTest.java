package com.a02.boot.demo;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.a02.boot.framework.web.config.WebBannerAutoConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;

class StartupBannerTest {

    private final MockEnvironment environment = new MockEnvironment()
            .withProperty("server.port", "0")
            .withProperty("local.server.port", "18083");

    @Test
    void showsDefaultLinksWithActualPort() {
        assertThat(banner()).contains("http://localhost:18083/swagger-ui.html",
                "http://localhost:18083/v3/api-docs");
    }

    @Test
    void loopbackBindingOnlyShowsLocalLinksOnThatAddress() {
        environment.withProperty("server.address", "127.0.0.2")
                .withProperty("server.servlet.context-path", "/catalog");
        assertThat(banner()).contains("Local:", "http://127.0.0.2:18083/catalog/swagger-ui.html",
                        "http://127.0.0.2:18083/catalog/v3/api-docs")
                .doesNotContain("Network:", "localhost");
    }

    @Test
    void specificInterfaceUsesItsOwnAddressForAllLinks() {
        environment.withProperty("server.address", "192.0.2.15")
                .withProperty("server.ssl.enabled", "true");
        assertThat(banner()).contains("Network:", "https://192.0.2.15:18083/swagger-ui.html",
                        "https://192.0.2.15:18083/v3/api-docs")
                .doesNotContain("Local:", "localhost");
    }

    @Test
    void keepsTheConfiguredHostNameForHttps() {
        environment.withProperty("server.address", "localhost")
                .withProperty("server.ssl.enabled", "true");
        assertThat(banner()).contains("https://localhost:18083/v3/api-docs")
                .doesNotContain("Network:");
    }

    @ParameterizedTest
    @ValueSource(strings = {"::1", "[::1]"})
    void ipv6LoopbackUsesOnePairOfBrackets(String address) {
        environment.withProperty("server.address", address);
        assertThat(banner()).contains("http://[::1]:18083/v3/api-docs")
                .doesNotContain("Network:", "localhost");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.0.0.0", "::"})
    void wildcardBindingKeepsTheDefaultLocalLinks(String address) {
        environment.withProperty("server.address", address);
        assertThat(banner()).contains("Local:", "http://localhost:18083/v3/api-docs");
    }

    @Test
    void usesBothCustomPathsUnderServletContext() {
        environment.withProperty("server.servlet.context-path", "/catalog")
                .withProperty("springdoc.api-docs.path", "/openapi.json")
                .withProperty("springdoc.swagger-ui.path", "/reference");
        assertThat(banner()).contains("http://localhost:18083/catalog/reference",
                        "http://localhost:18083/catalog/openapi.json")
                .doesNotContain("/v3/api-docs", "/swagger-ui.html");
    }

    @Test
    void disablingUiKeepsTheJsonLink() {
        environment.withProperty("springdoc.swagger-ui.enabled", "false");
        assertThat(banner()).contains("http://localhost:18083/v3/api-docs")
                .doesNotContain("Swagger UI");
    }

    @Test
    void disablingApiDocsHidesBothLinks() {
        environment.withProperty("springdoc.api-docs.enabled", "false");
        assertThat(banner()).contains("Local:").doesNotContain("API Docs", "Swagger UI");
    }

    @Test
    void respectsTheStarterSwitch() {
        environment.withProperty("a02.web.springdoc.enabled", "false");
        assertThat(banner()).contains("Local:").doesNotContain("API Docs", "Swagger UI");
    }

    @Test
    void showsHttpsLinksWithTheActualPortAndContext() {
        environment.withProperty("server.ssl.enabled", "true")
                .withProperty("server.servlet.context-path", "/catalog");
        assertThat(banner()).contains("https://localhost:18083/catalog/swagger-ui.html",
                        "https://localhost:18083/catalog/v3/api-docs")
                .doesNotContain("http://");
    }

    @Test
    void usesBootSslDefaultsWhenOnlyABundleIsConfigured() {
        environment.withProperty("server.ssl.bundle", "demo");
        assertThat(banner()).contains("https://localhost:18083/v3/api-docs")
                .doesNotContain("http://");
    }

    @Test
    void explicitDisableOverridesSslBundle() {
        environment.withProperty("server.ssl.bundle", "demo")
                .withProperty("server.ssl.enabled", "false");
        assertThat(banner()).contains("http://localhost:18083/v3/api-docs")
                .doesNotContain("https://");
    }

    @Test
    void rootContextDoesNotDuplicateTheSlashInDocLinks() {
        environment.withProperty("server.servlet.context-path", "/");
        assertThat(banner()).contains("http://localhost:18083/swagger-ui.html",
                        "http://localhost:18083/v3/api-docs")
                .doesNotContain(":18083//");
    }

    private String banner() {
        Logger logger = (Logger) LoggerFactory.getLogger(WebBannerAutoConfiguration.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            new WebBannerAutoConfiguration().startupBanner(environment).run(null);
            assertThat(appender.list).hasSize(1);
            return appender.list.get(0).getFormattedMessage();
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }
}
