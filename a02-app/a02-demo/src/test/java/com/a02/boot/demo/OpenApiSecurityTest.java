package com.a02.boot.demo;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "a02.web.springdoc.security.enabled=true")
@AutoConfigureMockMvc
class OpenApiSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @ParameterizedTest
    @ValueSource(strings = {"/v3/api-docs", "/v3/api-docs/default"})
    void bearerRequirementReferencesAValidComponentKey(String path) throws Exception {
        byte[] body = mockMvc.perform(get(path))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        JsonNode document = objectMapper.readTree(body);
        JsonNode schemes = document.at("/components/securitySchemes");
        assertThat(schemes.size()).isEqualTo(1);

        // OpenAPI 3.x 的组件键不能包含空格，根级 security 必须引用同一个键。
        String key = schemes.fieldNames().next();
        assertThat(key).matches("[a-zA-Z0-9._-]+");
        assertThat(schemes.path(key).path("type").asText()).isEqualTo("http");
        assertThat(schemes.path(key).path("scheme").asText()).isEqualTo("bearer");
        assertThat(document.at("/security/0").path(key).isArray()).isTrue();
    }
}
