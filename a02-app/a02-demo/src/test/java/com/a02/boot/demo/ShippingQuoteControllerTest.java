package com.a02.boot.demo;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ShippingQuoteControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void quotesStartedKilogramsInFen() throws Exception {
        mockMvc.perform(post("/demo/shipping/quote")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"weightKg\":1.001}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.billableKg").value(2))
                .andExpect(jsonPath("$.data.feeFen").value(1000));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"weightKg\":0}", "{\"weightKg\":-1}", "{\"weightKg\":30.001}"})
    void rejectsMissingOrOutOfRangeWeight(String body) throws Exception {
        mockMvc.perform(post("/demo/shipping/quote")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.data.feeFen").doesNotExist());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"weightKg\":1,\"weightKg\":3}",
            "{\"weightKg\":3,\"weightKg\":1}",
            "{\"weightKg\":1,\"weightKg\":1}",
            "{\"weightKg\":1,\"weight\\u004bg\":3}",
            "{\"extra\":{\"a\":1},\"weightKg\":1,\"weightKg\":3}"
    })
    void rejectsDuplicateWeightFieldWithClearError(String body) throws Exception {
        mockMvc.perform(post("/demo/shipping/quote")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("weightKg 字段重复，请只提供一个重量"))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"weightKg\":1,\"note\":\"x\"}",
            "{\"weightKg\":1,\"extra\":{\"weightKg\":3}}",
            "{\"weightKg\":1,\"extra\":{\"weightKg\":2,\"weightKg\":3}}",
            "{\"weightKg\":1,\"note\":\"\\\"weightKg\\\":3\"}",
            "{\"weightKg\":1}{\"weightKg\":3}"
    })
    void keepsQuotingWhenWeightFieldIsNotDuplicatedOnTheRootObject(String body) throws Exception {
        mockMvc.perform(post("/demo/shipping/quote")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.billableKg").value(1))
                .andExpect(jsonPath("$.data.feeFen").value(800));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"weightKg\":", ""})
    void keepsRejectingUnreadableBody(String body) throws Exception {
        mockMvc.perform(post("/demo/shipping/quote")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("请求参数错误"));
    }
}