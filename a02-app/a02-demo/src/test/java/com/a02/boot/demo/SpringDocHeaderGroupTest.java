package com.a02.boot.demo;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "a02.web.springdoc.groups[0].name=v1",
        "a02.web.springdoc.groups[0].headers-to-match[0]=X-Api-Version=1",
        "a02.web.springdoc.groups[1].name=v2",
        "a02.web.springdoc.groups[1].headers-to-match[0]=X-Api-Version=2",
        "a02.web.springdoc.groups[2].name=all"
})
@AutoConfigureMockMvc
@Import(SpringDocHeaderGroupTest.VersionedController.class)
class SpringDocHeaderGroupTest {

    @Autowired
    private MockMvc mvc;

    @ParameterizedTest
    @ValueSource(strings = {"1", "2"})
    void eachDocumentDescribesTheHandlerSelectedByMvc(String version) throws Exception {
        mvc.perform(get("/reports").header("X-Api-Version", version))
                .andExpect(status().isOk())
                .andExpect(content().string("v" + version));

        mvc.perform(get("/v3/api-docs/v" + version))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/reports'].get.operationId").value("reportV" + version))
                .andExpect(jsonPath("$.paths['/demo/hello']").doesNotExist());
    }

    @Test
    void groupWithoutHeaderFilterKeepsBothKindsOfRoutes() throws Exception {
        mvc.perform(get("/v3/api-docs/all"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/reports'].get").exists())
                .andExpect(jsonPath("$.paths['/demo/hello'].get").exists());
    }

    @TestComponent
    @RestController
    static class VersionedController {
        @GetMapping(path = "/reports", headers = "X-Api-Version=1")
        public String reportV1() {
            return "v1";
        }

        @GetMapping(path = "/reports", headers = "X-Api-Version=2")
        public String reportV2() {
            return "v2";
        }
    }
}
