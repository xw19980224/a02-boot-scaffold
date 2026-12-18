package com.a02.boot.demo;

import com.a02.boot.framework.web.log.annotation.WebLog;
import com.a02.boot.framework.web.log.aspect.LogAspect;
import com.a02.boot.framework.web.log.entity.ApiLog;
import com.a02.boot.framework.web.log.event.WebLogEvent;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class WebLogBinaryTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private final List<ApiLog> events = new ArrayList<>();
    private Endpoint endpoint;

    @BeforeEach
    void setUp() {
        AspectJProxyFactory proxy = new AspectJProxyFactory(new Endpoint());
        proxy.addAspect(new LogAspect(mapper, event -> events.add(((WebLogEvent) event).getApiLog())));
        endpoint = proxy.getProxy();
    }

    @Test
    void logsOnlyTheSizeWhileMvcReturnsTheOriginalBytes() throws Exception {
        byte[] payload = new byte[1024 * 1024];
        new Random(42).nextBytes(payload);
        MockMvcBuilders.standaloneSetup(endpoint).build()
                .perform(post("/echo").contentType(MediaType.APPLICATION_OCTET_STREAM).content(payload))
                .andExpect(status().isOk())
                .andExpect(content().bytes(payload));

        assertThat(events).singleElement().satisfies(event -> {
            assertThat(event.getRequest().length()).isLessThan(100);
            assertThat(event.getResponse().length()).isLessThan(200);
            assertThat(mapper.readTree(event.getRequest()).path("payload").asText()).isEqualTo("[bytes=1048576]");
            JsonNode response = mapper.readTree(event.getResponse());
            assertThat(response.path("body").asText()).isEqualTo("[bytes=1048576]");
            assertThat(response.path("statusCode").asText()).isEqualTo("OK");
        });
    }

    @Test
    void preservesExclusionsAndSummarizesBareByteArrayResults() {
        byte[] data = new byte[0];
        assertThat(endpoint.raw(data)).isSameAs(data);
        assertThat(events).singleElement().satisfies(event -> {
            assertThat(event.getRequest()).isEqualTo("{\"data\":\"******\"}");
            assertThat(event.getResponse()).isEqualTo("\"[bytes=0]\"");
        });
    }

    @Test
    void handlesNestedBytesWithoutChangingBusinessJsonOrMaskingRules() throws Exception {
        Attachment file = new Attachment("report", new byte[]{1, 2, 3}, "sample");
        assertThat(endpoint.save(file)).isSameAs(file);
        assertThat(mapper.writeValueAsString(file)).contains("\"data\":\"AQID\"");
        assertThat(events).singleElement().satisfies(event -> {
            JsonNode logged = mapper.readTree(event.getRequest()).path("file");
            assertThat(logged.path("name").asText()).isEqualTo("report");
            assertThat(logged.path("data").asText()).isEqualTo("[bytes=3]");
            assertThat(logged.path("token").asText()).isEqualTo("******");
            assertThat(mapper.readTree(event.getResponse())).isEqualTo(logged);
        });
    }

    @Test
    void respectsNonEmptyInclusionForEmptyAttachments() {
        endpoint.save(new Attachment("report", new byte[0], "sample"));
        assertThat(events).singleElement().satisfies(event -> {
            assertThat(mapper.readTree(event.getRequest()).path("file").has("data")).isFalse();
            assertThat(mapper.readTree(event.getResponse()).has("data")).isFalse();
        });
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    record Attachment(String name, byte[] data, String token) {
    }

    @RestController
    static class Endpoint {
        @WebLog
        @PostMapping("/echo")
        public ResponseEntity<byte[]> echo(@RequestBody byte[] payload) {
            return ResponseEntity.ok(payload);
        }

        @WebLog(excludeParamNames = "data")
        public byte[] raw(byte[] data) {
            return data;
        }

        @WebLog
        public Attachment save(Attachment file) {
            return file;
        }
    }
}
