package com.a02.boot.demo;

import com.a02.boot.framework.common.domain.ApiResponse;
import com.a02.boot.framework.common.enums.BasicEnum;
import com.a02.boot.framework.common.enums.StatusEnum;
import com.a02.boot.framework.core.validation.Flag;
import com.a02.boot.framework.core.validation.InEnum;
import com.a02.boot.framework.web.config.SpringDocAutoConfiguration;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.groups.Default;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "a02.web.springdoc.validation-enums=true")
@AutoConfigureMockMvc
@Import(ValidationEnumDocsTest.TestController.class)
class ValidationEnumDocsTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void customizerIsOptInAndRespectsSpringDocSwitch() {
        var runner = new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(SpringDocAutoConfiguration.class));
        runner.run(ctx -> assertThat(ctx).doesNotHaveBean("validationEnumCustomizer"));
        var enabled = runner.withPropertyValues("a02.web.springdoc.validation-enums=true");
        enabled.run(ctx -> assertThat(ctx).hasBean("validationEnumCustomizer"));
        enabled.withPropertyValues("a02.web.springdoc.enabled=false")
                .run(ctx -> assertThat(ctx).doesNotHaveBean("validationEnumCustomizer"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/v3/api-docs", "/v3/api-docs/default"})
    void docsShowTypedCodesWithoutOverridingExistingChoices(String path) throws Exception {
        String fields = "$.components.schemas.StateRequest.properties.";
        mvc.perform(get(path))
                .andExpect(status().isOk())
                .andExpect(jsonPath(fields + "status.enum", contains(0, 1)))
                .andExpect(jsonPath(fields + "channel.enum", contains("web", "app")))
                .andExpect(jsonPath(fields + "priority.enum", contains(-1, 2)))
                .andExpect(jsonPath(fields + "both.enum", contains(1)))
                .andExpect(jsonPath(fields + "mismatch.enum").doesNotExist())
                .andExpect(jsonPath(fields + "disjoint.enum").doesNotExist())
                .andExpect(jsonPath(fields + "manual.enum", contains("web")))
                .andExpect(jsonPath(fields + "grouped.enum").doesNotExist())
                .andExpect(jsonPath(fields + "plain.enum").doesNotExist());
    }

    @Test
    void documentedStatusMatchesValidation() throws Exception {
        for (int status : new int[]{0, 1, 2}) {
            mvc.perform(post("/test/states").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"status\":" + status + "}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(status == 2 ? 400 : 200));
        }
    }

    @TestComponent
    @RestController
    static class TestController {

        @PostMapping("/test/states")
        ApiResponse<Void> create(@Valid @RequestBody StateRequest request) {
            return ApiResponse.success();
        }
    }

    static class StateRequest {
        @InEnum(StatusEnum.class) public Integer status;
        @InEnum(value = Channel.class, groups = Default.class) public String channel;
        @Flag({"-1", "2", "2", "01", "x", "2147483648"}) public Integer priority;
        @Flag({"1", "2"}) @InEnum(StatusEnum.class) public Integer both;
        @InEnum(StatusEnum.class) public Long mismatch;
        @Flag("2") @InEnum(StatusEnum.class) public Integer disjoint;
        @Schema(allowableValues = "web") @InEnum(Channel.class) public String manual;
        @InEnum(value = StatusEnum.class, groups = Update.class) public Integer grouped;
        public Integer plain;
    }

    interface Update { }

    enum Channel implements BasicEnum<String, Channel> {
        WEB, APP, LEGACY_APP;

        @Override
        public String getCode() {
            return this == WEB ? "web" : "app";
        }
    }
}
