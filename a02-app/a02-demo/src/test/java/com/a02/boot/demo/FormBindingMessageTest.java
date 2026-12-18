package com.a02.boot.demo;

import com.a02.boot.framework.common.domain.ApiResponse;
import com.a02.boot.framework.web.exception.GlobalExceptionHandler;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import org.junit.jupiter.api.Test;
import org.springframework.beans.MutablePropertyValues;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.BindException;
import org.springframework.validation.DataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RestController;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 表单类型转换失败时，保留业务校验文案，不展示框架生成的转换异常。 */
class FormBindingMessageTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @TestComponent
    @RestController
    static class SearchController {
        @GetMapping("/search")
        ApiResponse<Integer> search(@Valid @ModelAttribute Query query) {
            return ApiResponse.success(query.getPage());
        }
    }

    @Data
    static class Query {
        private Integer page;

        @NotBlank(message = "请填写店名")
        private String shop;
    }

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new SearchController())
            .setControllerAdvice(handler)
            .build();

    @Test
    void invalidPageUsesValidationFallback() throws Exception {
        mvc.perform(get("/search").param("page", "abc").param("shop", "示例店"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("参数校验失败"))
                .andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    void conversionErrorDoesNotHideConstraintMessage() throws Exception {
        mvc.perform(get("/search").param("page", "abc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("请填写店名"));
    }

    @Test
    void bindingHandlerUsesItsOwnFallbackAndKeepsGlobalMessage() {
        DataBinder binder = new DataBinder(new Query());
        binder.bind(new MutablePropertyValues().add("page", "abc"));
        BindException exception = new BindException(binder.getBindingResult());
        assertTrue(exception.getFieldError("page").isBindingFailure());
        var response = handler.handleBindException(exception);
        assertEquals(400, response.getCode());
        assertEquals("参数绑定失败", response.getMessage());

        exception.reject("query.invalid", "请至少填写一个查询条件");
        assertEquals("请至少填写一个查询条件", handler.handleBindException(exception).getMessage());
    }

    @Test
    void validPageStillReachesController() throws Exception {
        mvc.perform(get("/search").param("page", "2").param("shop", "示例店"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value(2));
    }
}
