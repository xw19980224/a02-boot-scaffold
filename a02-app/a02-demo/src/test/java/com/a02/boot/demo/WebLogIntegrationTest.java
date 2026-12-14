package com.a02.boot.demo;

import com.a02.boot.framework.web.log.entity.ApiLog;
import com.a02.boot.framework.web.log.event.WebLogEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 从 HTTP 请求到操作日志事件，验证过滤器、切面和事件发布之间的配合。
 */
@SpringBootTest
@AutoConfigureMockMvc
@RecordApplicationEvents
class WebLogIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"   ", "trace-from-client"})
    void createUserPublishesOneEventWithResponseTraceId(String traceId, ApplicationEvents events)
            throws Exception {
        var request = post("/demo/users")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"username":"alice","mobile":"13800138000","email":"alice@example.com"}
                        """);
        if (traceId != null) {
            request.header("X-Trace-Id", traceId);
        }

        var response = mockMvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn().getResponse();
        String responseId = response.getHeader("X-Trace-Id");
        if (traceId == null || traceId.isBlank()) {
            assertThat(responseId).matches("[0-9a-fA-F]{32}");
        } else {
            assertThat(responseId).isEqualTo(traceId);
        }

        var logs = events.stream(WebLogEvent.class).map(WebLogEvent::getApiLog).toList();
        assertThat(logs).hasSize(1);
        ApiLog log = logs.get(0);
        assertThat(log.getTraceId()).isEqualTo(responseId);
        assertThat(log.getHttpMethod()).isEqualTo("POST");
        assertThat(log.getUrl()).isEqualTo("/demo/users");
        assertThat(log.getBusinessType()).isEqualTo("INSERT");
        assertThat(log.getStatus()).isZero();
        var data = objectMapper.readTree(log.getResponse()).path("data");
        assertThat(data.path("mobile").asText()).isEqualTo("138****8000");
        assertThat(data.path("email").asText()).isEqualTo("a***@example.com");
    }

    @Test
    void invalidRequestDoesNotRecordAnInsert(ApplicationEvents events) throws Exception {
        mockMvc.perform(post("/demo/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":" "}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));

        assertThat(events.stream(WebLogEvent.class)).isEmpty();
    }

    @Test
    void unannotatedEndpointDoesNotPublishWebLog(ApplicationEvents events) throws Exception {
        mockMvc.perform(get("/demo/hello"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        assertThat(events.stream(WebLogEvent.class)).isEmpty();
    }
}
