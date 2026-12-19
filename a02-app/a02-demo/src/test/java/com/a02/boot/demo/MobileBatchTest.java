package com.a02.boot.demo;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.Collections;
import java.util.Map;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class MobileBatchTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper mapper;

    private ResultActions check(String json) throws Exception {
        return mvc.perform(post("/demo/mobiles/check")
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isOk());
    }

    @Test
    void returnsEveryBadIndexOnceInNumericOrderWithoutEchoingInput() throws Exception {
        check("""
                {"mobiles":["13800138000",null," ","123","","13800138000",
                            "13800138000","13800138000","13800138000","13800138000","123"]}
                """)
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.data.invalidIndexes", contains(1, 2, 3, 4, 10)))
                .andExpect(content().string(not(containsString("13800138000"))))
                .andExpect(content().string(not(containsString("\"123\""))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "null", "{\"mobiles\":null}", "{\"mobiles\":[]}"})
    void requiresANonEmptyBatch(String json) throws Exception {
        check(json).andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    void acceptsOneHundredValidItemsButRejectsOneHundredAndOne() throws Exception {
        check(batch(100)).andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.invalidIndexes").isArray())
                .andExpect(jsonPath("$.data.invalidIndexes").isEmpty());
        check(batch(101)).andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.data").isEmpty());
    }

    private String batch(int size) throws Exception {
        return mapper.writeValueAsString(Map.of("mobiles", Collections.nCopies(size, "13800138000")));
    }
}
