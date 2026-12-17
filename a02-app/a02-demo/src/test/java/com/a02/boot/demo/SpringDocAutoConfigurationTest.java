package com.a02.boot.demo;

import com.a02.boot.framework.web.config.SpringDocAutoConfiguration;
import io.swagger.v3.oas.models.OpenAPI;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SpringDocAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withAllowBeanDefinitionOverriding(false)
            .withConfiguration(AutoConfigurations.of(SpringDocAutoConfiguration.class));

    @Test
    void createsDefaultDocumentFromProperties() {
        runner.withPropertyValues("a02.web.springdoc.title=Demo API").run(context -> {
            assertThat(context).hasSingleBean(OpenAPI.class);
            assertThat(context.getBean(OpenAPI.class).getInfo().getTitle()).isEqualTo("Demo API");
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"openAPI", "customDocument"})
    void keepsApplicationDocumentAndStillConfiguresGroups(String beanName) {
        OpenAPI document = new OpenAPI();
        runner.withBean(beanName, OpenAPI.class, () -> document).run(context -> {
            assertThat(context).hasSingleBean(OpenAPI.class).hasBean("groupedOpenApis");
            assertThat(context.getBean(OpenAPI.class)).isSameAs(document);
        });
    }

    @Test
    void bindsGroupPathsAlongsideApplicationDocument() {
        runner.withBean("ordersDocument", OpenAPI.class, OpenAPI::new)
                .withPropertyValues("a02.web.springdoc.groups[0].name=orders",
                        "a02.web.springdoc.groups[0].paths-to-match[0]=/orders/**")
                .run(context -> {
                    List<?> groups = context.getBean("groupedOpenApis", List.class);
                    assertThat(groups).hasSize(1);
                    assertThat(groups.get(0)).isInstanceOfSatisfying(GroupedOpenApi.class, group -> {
                        assertThat(group.getGroup()).isEqualTo("orders");
                        assertThat(group.getPathsToMatch()).containsExactly("/orders/**");
                    });
                });
    }

    @Test
    void respectsDisabledFlag() {
        runner.withPropertyValues("a02.web.springdoc.enabled=false").run(context ->
                assertThat(context).doesNotHaveBean(OpenAPI.class).doesNotHaveBean("groupedOpenApis"));
    }
}
