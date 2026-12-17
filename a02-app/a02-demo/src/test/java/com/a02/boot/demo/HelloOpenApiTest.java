package com.a02.boot.demo;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class HelloOpenApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper mapper;

    @ParameterizedTest
    @CsvSource({
            "/demo/hello, 'Hello, A02'",
            "/demo/hello?name=Worker, 'Hello, Worker'"
    })
    void keepsGreetingJson(String url, String expectedMessage) throws Exception {
        JsonNode response = read(url);
        assertThat(response.path("code").intValue()).isEqualTo(200);
        JsonNode data = response.path("data");
        assertThat(data.size()).isEqualTo(2);
        assertThat(data.path("message").textValue()).isEqualTo(expectedMessage);
        LocalDateTime.parse(data.path("time").textValue());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/v3/api-docs", "/v3/api-docs/default"})
    void documentsGreetingFields(String url) throws Exception {
        JsonNode doc = read(url);
        JsonNode content = doc.at("/paths/~1demo~1hello/get/responses/200/content");
        JsonNode media = content.has("application/json") ? content.get("application/json") : content.path("*/*");
        JsonNode response = resolve(doc, media.path("schema"));
        JsonNode data = resolve(doc, response.at("/properties/data"));

        JsonNode message = data.at("/properties/message");
        assertThat(message.path("type").asText()).isEqualTo("string");
        assertThat(message.path("example").asText()).isEqualTo("Hello, A02");
        JsonNode time = data.at("/properties/time");
        assertThat(time.path("type").asText()).isEqualTo("string");
        assertThat(time.path("format").asText()).isEqualTo("date-time-local");
        LocalDateTime.parse(time.path("example").textValue());
        assertThat(data.path("required")).extracting(JsonNode::asText)
                .containsExactlyInAnyOrder("message", "time");
    }

    private JsonNode read(String url) throws Exception {
        return mapper.readTree(mockMvc.perform(get(url)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray());
    }

    private JsonNode resolve(JsonNode doc, JsonNode schema) {
        // 沿文档内部引用查找模型，不依赖 SpringDoc 生成的类名。
        String ref = schema.path("$ref").asText();
        return ref.startsWith("#/") ? doc.at(ref.substring(1)) : schema;
    }
}
