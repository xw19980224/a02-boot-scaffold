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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "a02.web.springdoc.groups[0].name=reports",
        "a02.web.springdoc.groups[0].paths-to-match[0]=/demo/**",
        "a02.web.springdoc.groups[0].packages-to-scan[0]=com.a02.boot.demo",
        "a02.web.springdoc.groups[0].packages-to-exclude[0]=com.a02.boot.demo.controller",
        "a02.web.springdoc.groups[1].name=all",
        "a02.web.springdoc.groups[1].paths-to-match[0]=/demo/**"
})
@AutoConfigureMockMvc
@Import(SpringDocPackageExclusionTest.ReportController.class)
class SpringDocPackageExclusionTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void excludesControllersByPackageOnlyInTheConfiguredGroup() throws Exception {
        mockMvc.perform(get("/v3/api-docs/reports"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/demo/report'].get").exists())
                .andExpect(jsonPath("$.paths['/demo/hello']").doesNotExist());

        mockMvc.perform(get("/v3/api-docs/all"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/demo/report'].get").exists())
                .andExpect(jsonPath("$.paths['/demo/hello'].get").exists());

        mockMvc.perform(get("/demo/hello"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
    }

    @TestComponent
    @RestController
    static class ReportController {
        @GetMapping("/demo/report")
        public String report() {
            return "report";
        }
    }
}
