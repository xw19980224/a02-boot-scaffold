package com.a02.boot.demo;

import com.a02.boot.framework.web.config.SpringDocAutoConfiguration;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class SpringDocSecuritySchemeTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(SpringDocAutoConfiguration.class));

    @Test
    void defaultAuthorizationHeaderUsesHttpBearerScheme() {
        contextRunner.run(context -> {
            OpenAPI openAPI = context.getBean(OpenAPI.class);
            SecurityScheme scheme = openAPI.getComponents().getSecuritySchemes().get("Bearer Token");

            assertThat(scheme).isNotNull();
            assertThat(scheme.getType()).isEqualTo(SecurityScheme.Type.HTTP);
            assertThat(scheme.getScheme()).isEqualTo("bearer");
            assertThat(scheme.getBearerFormat()).isEqualTo("JWT");
            assertThat(openAPI.getSecurity()).anyMatch(req -> req.containsKey("Bearer Token"));
        });
    }

    @Test
    void customHeaderNameUsesApiKeyHeaderScheme() {
        contextRunner
                .withPropertyValues("a02.web.springdoc.security.header-name=satoken")
                .run(context -> {
                    OpenAPI openAPI = context.getBean(OpenAPI.class);
                    SecurityScheme scheme = openAPI.getComponents().getSecuritySchemes().get("Bearer Token");

                    assertThat(scheme).isNotNull();
                    assertThat(scheme.getType()).isEqualTo(SecurityScheme.Type.APIKEY);
                    assertThat(scheme.getIn()).isEqualTo(SecurityScheme.In.HEADER);
                    assertThat(scheme.getName()).isEqualTo("satoken");
                    assertThat(scheme.getScheme()).isNull();
                    assertThat(scheme.getBearerFormat()).isNull();
                });
    }

    @Test
    void caseInsensitiveAuthorizationHeaderStillUsesHttpBearerScheme() {
        contextRunner
                .withPropertyValues("a02.web.springdoc.security.header-name=  authorization  ")
                .run(context -> {
                    OpenAPI openAPI = context.getBean(OpenAPI.class);
                    SecurityScheme scheme = openAPI.getComponents().getSecuritySchemes().get("Bearer Token");

                    assertThat(scheme).isNotNull();
                    assertThat(scheme.getType()).isEqualTo(SecurityScheme.Type.HTTP);
                    assertThat(scheme.getScheme()).isEqualTo("bearer");
                });
    }

    @Test
    void customSchemeAndTrimmedHeaderNameAreHonored() {
        contextRunner
                .withPropertyValues(
                        "a02.web.springdoc.security.scheme-name=Token Auth",
                        "a02.web.springdoc.security.header-name=  X-Token  "
                )
                .run(context -> {
                    OpenAPI openAPI = context.getBean(OpenAPI.class);
                    SecurityScheme scheme = openAPI.getComponents().getSecuritySchemes().get("Token Auth");

                    assertThat(scheme).isNotNull();
                    assertThat(scheme.getType()).isEqualTo(SecurityScheme.Type.APIKEY);
                    assertThat(scheme.getIn()).isEqualTo(SecurityScheme.In.HEADER);
                    assertThat(scheme.getName()).isEqualTo("X-Token");
                    assertThat(openAPI.getSecurity()).anyMatch(req -> req.containsKey("Token Auth"));
                });
    }

    @Test
    void disabledSecurityDoesNotAttachScheme() {
        contextRunner
                .withPropertyValues("a02.web.springdoc.security.enabled=false")
                .run(context -> {
                    OpenAPI openAPI = context.getBean(OpenAPI.class);
                    assertThat(openAPI.getComponents()).isNull();
                    assertThat(openAPI.getSecurity()).isNull();
                });
    }
}
