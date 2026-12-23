package com.a02.boot.demo.controller;

import com.a02.boot.framework.common.domain.ApiResponse;
import com.a02.boot.framework.core.validation.Mobile;
import com.a02.boot.framework.web.desensitize.annotation.Desensitize;
import com.a02.boot.framework.web.desensitize.enums.DesensitizeType;
import com.a02.boot.framework.web.log.annotation.WebLog;
import com.a02.boot.framework.web.log.enums.BusinessType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;

/**
 * 示例接口：演示统一响应、参数校验、脱敏与操作日志。
 */
@RestController
@RequestMapping("/demo")
public class DemoController {

    /**
     * 返回问候语和服务器本地时间。
     *
     * @param name 称呼，省略时使用 A02
     * @return 包含问候语和时间的统一响应
     */
    @GetMapping("/hello")
    public ApiResponse<HelloVO> hello(@RequestParam(defaultValue = "A02") String name) {
        return ApiResponse.success(new HelloVO("Hello, " + name, LocalDateTime.now()));
    }

    /**
     * 问候响应。
     *
     * @param message 问候语
     * @param time    服务器本地时间，不含时区偏移
     */
    public record HelloVO(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "Hello, A02")
            String message,
            @Schema(type = "string", format = "date-time-local", requiredMode = Schema.RequiredMode.REQUIRED,
                    description = "服务器本地时间，不含时区偏移", example = "2026-03-14T17:11:30.123")
            LocalDateTime time) {
    }

    /**
     * 演示 @Valid 参数校验、@WebLog 操作日志与 @Desensitize 返回脱敏。
     */
    @PostMapping("/users")
    @WebLog(title = "创建用户", businessType = BusinessType.INSERT)
    public ApiResponse<UserVO> createUser(@Valid @RequestBody CreateUserRequest request) {
        UserVO user = new UserVO();
        user.setId(1L);
        user.setUsername(request.getUsername());
        user.setMobile(request.getMobile());
        user.setEmail(request.getEmail());
        return ApiResponse.success(user);
    }

    /**
     * 创建用户请求。
     */
    @Data
    public static class CreateUserRequest {

        @NotBlank(message = "用户名不能为空")
        private String username;

        @Mobile
        private String mobile;

        @Email(message = "邮箱格式不正确")
        private String email;
    }

    /**
     * 创建用户响应，手机号、邮箱返回时自动脱敏。
     */
    @Data
    public static class UserVO {

        private Long id;

        private String username;

        @Desensitize(type = DesensitizeType.PHONE)
        private String mobile;

        @Desensitize(type = DesensitizeType.EMAIL)
        private String email;
    }
}
