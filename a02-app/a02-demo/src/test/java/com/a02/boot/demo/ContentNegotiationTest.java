package com.a02.boot.demo;

import com.a02.boot.demo.controller.DemoController;
import com.a02.boot.framework.web.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 覆盖匹配 produces 和写出返回值两个阶段的内容协商。 */
class ContentNegotiationTest {

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new TextEndpoint(), new DemoController())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    void incompatibleProducesKeeps406EvenWhenJsonErrorsAreWritable() throws Exception {
        mvc.perform(get("/plain").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotAcceptable())
                .andExpect(header().string(HttpHeaders.ACCEPT, MediaType.TEXT_PLAIN_VALUE))
                .andExpect(content().string(""));
    }

    @Test
    void missingConverterDoesNotForceAJsonBody() throws Exception {
        mvc.perform(get("/demo/hello").accept(MediaType.IMAGE_PNG))
                .andExpect(status().isNotAcceptable())
                .andExpect(header().string(HttpHeaders.ACCEPT, containsString(MediaType.APPLICATION_JSON_VALUE)))
                .andExpect(content().string(""));
    }

    @Test
    void compatibleAlternativeStillReturnsTheOriginalContent() throws Exception {
        mvc.perform(get("/plain").header(HttpHeaders.ACCEPT, "application/json, text/plain;q=0.8"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_PLAIN))
                .andExpect(content().string("ok"));
    }

    @RestController
    class TextEndpoint {
        @GetMapping(value = "/plain", produces = MediaType.TEXT_PLAIN_VALUE)
        String plain() {
            return "ok";
        }
    }
}
