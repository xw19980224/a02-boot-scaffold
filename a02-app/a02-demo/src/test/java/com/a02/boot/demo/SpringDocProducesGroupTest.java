package com.a02.boot.demo;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "a02.web.springdoc.groups[0].name=json",
        "a02.web.springdoc.groups[0].paths-to-match=/reports/**",
        "a02.web.springdoc.groups[0].produces-to-match=application/json",
        "a02.web.springdoc.groups[1].name=csv",
        "a02.web.springdoc.groups[1].paths-to-match=/reports/**",
        "a02.web.springdoc.groups[1].produces-to-match=text/csv",
        "a02.web.springdoc.groups[2].name=all-reports",
        "a02.web.springdoc.groups[2].paths-to-match=/reports/**",
        "a02.web.springdoc.groups[3].name=both",
        "a02.web.springdoc.groups[3].paths-to-match=/reports/**",
        "a02.web.springdoc.groups[3].produces-to-match=text/csv,application/json"
})
@AutoConfigureMockMvc
@Import(SpringDocProducesGroupTest.ReportController.class)
class SpringDocProducesGroupTest {

    private static final String CONTENT = "$.paths['/reports/orders'].get.responses['200'].content";

    @Autowired
    private MockMvc mvc;

    @Test
    void separatesHandlersWithTheSamePathAndMethod() throws Exception {
        mvc.perform(get("/v3/api-docs/json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(CONTENT + "['application/json']").exists())
                .andExpect(jsonPath(CONTENT + "['text/csv']").doesNotExist())
                .andExpect(jsonPath("$.paths['/reports/summary']").doesNotExist())
                .andExpect(jsonPath("$.paths['/other/orders']").doesNotExist());
        mvc.perform(get("/v3/api-docs/csv"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(CONTENT + "['text/csv']").exists())
                .andExpect(jsonPath(CONTENT + "['application/json']").doesNotExist());
    }

    @Test
    void matchesTheCompleteSetOfDeclaredMediaTypesRegardlessOfOrder() throws Exception {
        mvc.perform(get("/v3/api-docs/both"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/reports/summary'].get").exists())
                .andExpect(jsonPath("$.paths['/reports/orders']").doesNotExist());
    }

    @Test
    void omittingTheFilterKeepsBothRepresentations() throws Exception {
        mvc.perform(get("/v3/api-docs/all-reports"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(CONTENT + "['application/json']").exists())
                .andExpect(jsonPath(CONTENT + "['text/csv']").exists());
    }

    @TestComponent
    @RestController
    static class ReportController {
        @GetMapping(value = {"/reports/orders", "/other/orders"}, produces = "application/json")
        public Map<String, Integer> orders() {
            return Map.of("total", 2);
        }

        @GetMapping(value = "/reports/orders", produces = "text/csv")
        public String ordersCsv() {
            return "total\n2\n";
        }

        @GetMapping(value = "/reports/summary", produces = {"application/json", "text/csv"})
        public String summary() {
            return "2";
        }
    }
}
