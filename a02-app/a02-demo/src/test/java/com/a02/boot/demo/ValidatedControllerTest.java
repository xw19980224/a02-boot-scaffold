package com.a02.boot.demo;

import com.a02.boot.framework.common.domain.ApiResponse;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = {DemoApplication.class, ValidatedControllerTest.Pages.class,
        ValidatedControllerTest.PageService.class})
@AutoConfigureMockMvc
class ValidatedControllerTest {

    @Autowired
    MockMvc mvc;

    @ParameterizedTest
    @ValueSource(strings = {"/check/pages?size=0", "/check/pages/0", "/check/pages/0?size=0"})
    void reportsBadInputOnValidatedController(String uri) throws Exception {
        mvc.perform(get(uri)).andExpect(status().isOk())
                .andExpect(r -> assertInstanceOf(ConstraintViolationException.class, r.getResolvedException()))
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("请求参数错误"))
                .andExpect(jsonPath("$.data").isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/check/pages?size=1", "/check/pages?size=2", "/check/pages?size=3",
            "/check/internal", "/check/internal?size=0"})
    void serverFailuresAreNotBadInput(String uri) throws Exception {
        mvc.perform(get(uri).requestAttr("limit", 0)).andExpect(status().isOk())
                .andExpect(r -> assertInstanceOf(ConstraintViolationException.class, r.getResolvedException()))
                .andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.message").value("系统繁忙，请稍后再试"));
    }

    @Test
    void validRequestReachesController() throws Exception {
        mvc.perform(get("/check/pages/1?size=10")).andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value(10));
    }

    @Validated
    @TestComponent
    @RestController
    static class Pages {
        private final PageService service;

        Pages(PageService service) {
            this.service = service;
        }

        @NotNull
        @GetMapping({"/check/pages", "/check/pages/{page}"})
        public ApiResponse<Integer> list(@PathVariable(required = false) @Min(1) Integer page,
                                         @RequestParam(defaultValue = "10") @Min(1) int size) {
            return switch (size) {
                case 1 -> null;                      // 返回值约束失败
                case 2 -> service.list(page, 0);    // 同名、同签名的服务方法
                case 3 -> throw new ConstraintViolationException(Set.of());
                default -> ApiResponse.success(size);
            };
        }

        @GetMapping("/check/internal")
        public ApiResponse<Integer> internal(@RequestParam(defaultValue = "10") @Min(1) int size,
                                              @RequestAttribute @Min(1) int limit) {
            return ApiResponse.success(limit);
        }
    }

    @Validated
    static class PageService {
        public ApiResponse<Integer> list(Integer page, @Min(1) int size) {
            return ApiResponse.success(size);
        }
    }
}
