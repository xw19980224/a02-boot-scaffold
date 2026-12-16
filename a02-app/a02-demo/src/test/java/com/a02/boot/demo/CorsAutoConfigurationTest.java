package com.a02.boot.demo;

import com.a02.boot.framework.web.config.CorsAutoConfiguration;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.filter.CorsFilter;

import static org.assertj.core.api.Assertions.assertThat;

class CorsAutoConfigurationTest {

    private final WebApplicationContextRunner contextRunner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(CorsAutoConfiguration.class));

    @Test
    void respectsConfiguredAllowedOriginsWhenCredentialsEnabled() {
        contextRunner
                .withPropertyValues(
                        "a02.web.cors.allow-credentials=true",
                        "a02.web.cors.allowed-origins[0]=https://app.example.com"
                )
                .run(context -> {
                    CorsFilter filter = context.getBean(CorsFilter.class);

                    MockHttpServletResponse allowed = executeCorsRequest(filter, "https://app.example.com");
                    assertThat(allowed.getStatus()).isEqualTo(200);
                    assertThat(allowed.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN))
                            .isEqualTo("https://app.example.com");
                    assertThat(allowed.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS))
                            .isEqualTo("true");

                    MockHttpServletResponse rejected = executeCorsRequest(filter, "https://evil.example.com");
                    assertThat(rejected.getStatus()).isEqualTo(403);
                    assertThat(rejected.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)).isNull();

                    MockHttpServletResponse preflightRejected = executePreflightRequest(filter, "https://evil.example.com");
                    assertThat(preflightRejected.getStatus()).isEqualTo(403);
                    assertThat(preflightRejected.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)).isNull();
                });
    }

    @Test
    void respectsConfiguredAllowedOriginPatternsWhenCredentialsDisabled() {
        contextRunner
                .withPropertyValues(
                        "a02.web.cors.allow-credentials=false",
                        "a02.web.cors.allowed-origin-patterns[0]=https://*.example.com"
                )
                .run(context -> {
                    CorsFilter filter = context.getBean(CorsFilter.class);

                    MockHttpServletResponse allowed = executeCorsRequest(filter, "https://sub.example.com");
                    assertThat(allowed.getStatus()).isEqualTo(200);
                    assertThat(allowed.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN))
                            .isEqualTo("https://sub.example.com");
                    assertThat(allowed.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS)).isNull();

                    MockHttpServletResponse rejected = executeCorsRequest(filter, "https://evil.other.com");
                    assertThat(rejected.getStatus()).isEqualTo(403);
                    assertThat(rejected.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)).isNull();
                });
    }

    @Test
    void combinesExplicitOriginsAndPatternsWhenBothConfigured() {
        contextRunner
                .withPropertyValues(
                        "a02.web.cors.allow-credentials=true",
                        "a02.web.cors.allowed-origins[0]=https://app.example.com",
                        "a02.web.cors.allowed-origin-patterns[0]=https://*.partner.com"
                )
                .run(context -> {
                    CorsFilter filter = context.getBean(CorsFilter.class);

                    MockHttpServletResponse exactAllowed = executeCorsRequest(filter, "https://app.example.com");
                    assertThat(exactAllowed.getStatus()).isEqualTo(200);
                    assertThat(exactAllowed.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN))
                            .isEqualTo("https://app.example.com");

                    MockHttpServletResponse patternAllowed = executeCorsRequest(filter, "https://portal.partner.com");
                    assertThat(patternAllowed.getStatus()).isEqualTo(200);
                    assertThat(patternAllowed.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN))
                            .isEqualTo("https://portal.partner.com");

                    MockHttpServletResponse rejected = executeCorsRequest(filter, "https://evil.example.com");
                    assertThat(rejected.getStatus()).isEqualTo(403);
                    assertThat(rejected.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)).isNull();

                    MockHttpServletResponse preflightRejected = executePreflightRequest(filter, "https://evil.example.com");
                    assertThat(preflightRejected.getStatus()).isEqualTo(403);
                    assertThat(preflightRejected.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)).isNull();
                });
    }

    @Test
    void promotesWildcardOriginToPatternWhenCredentialsEnabled() {
        contextRunner
                .withPropertyValues(
                        "a02.web.cors.allow-credentials=true",
                        "a02.web.cors.allowed-origins[0]=*"
                )
                .run(context -> {
                    CorsFilter filter = context.getBean(CorsFilter.class);

                    MockHttpServletResponse allowed = executeCorsRequest(filter, "https://any.example.com");
                    assertThat(allowed.getStatus()).isEqualTo(200);
                    assertThat(allowed.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN))
                            .isEqualTo("https://any.example.com");
                    assertThat(allowed.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS))
                            .isEqualTo("true");
                });
    }

    @Test
    void preservesDefaultWildcardBehaviorWhenNothingConfigured() {
        contextRunner.run(context -> {
            CorsFilter filter = context.getBean(CorsFilter.class);
            MockHttpServletResponse response = executeCorsRequest(filter, "https://any.example.com");
            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(response.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)).isEqualTo("*");
            assertThat(response.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS)).isNull();
        });

        contextRunner
                .withPropertyValues("a02.web.cors.allow-credentials=true")
                .run(context -> {
                    CorsFilter filter = context.getBean(CorsFilter.class);
                    MockHttpServletResponse response = executeCorsRequest(filter, "https://any.example.com");
                    assertThat(response.getStatus()).isEqualTo(200);
                    assertThat(response.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN))
                            .isEqualTo("https://any.example.com");
                    assertThat(response.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS))
                            .isEqualTo("true");
                });
    }

    @Test
    void explicitEmptyAllowedOriginsBlocksCrossOriginRequestsEvenWithCredentials() {
        contextRunner
                .withPropertyValues(
                        "a02.web.cors.allow-credentials=true",
                        "a02.web.cors.allowed-origins="
                )
                .run(context -> {
                    CorsFilter filter = context.getBean(CorsFilter.class);
                    MockHttpServletResponse rejected = executeCorsRequest(filter, "https://evil.example.com");
                    assertThat(rejected.getStatus()).isEqualTo(403);
                    assertThat(rejected.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)).isNull();

                    MockHttpServletResponse preflightRejected = executePreflightRequest(filter, "https://evil.example.com");
                    assertThat(preflightRejected.getStatus()).isEqualTo(403);
                    assertThat(preflightRejected.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)).isNull();
                });
    }

    private MockHttpServletResponse executeCorsRequest(CorsFilter filter, String origin) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/demo/hello");
        request.setServerName("api.example.com");
        request.setScheme("https");
        request.setServerPort(443);
        request.addHeader(HttpHeaders.ORIGIN, origin);

        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = (req, res) -> ((MockHttpServletResponse) res).setStatus(200);
        filter.doFilter(request, response, chain);
        return response;
    }

    private MockHttpServletResponse executePreflightRequest(CorsFilter filter, String origin) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("OPTIONS", "/demo/hello");
        request.setServerName("api.example.com");
        request.setScheme("https");
        request.setServerPort(443);
        request.addHeader(HttpHeaders.ORIGIN, origin);
        request.addHeader(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST");

        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = (req, res) -> ((MockHttpServletResponse) res).setStatus(200);
        filter.doFilter(request, response, chain);
        return response;
    }
}
