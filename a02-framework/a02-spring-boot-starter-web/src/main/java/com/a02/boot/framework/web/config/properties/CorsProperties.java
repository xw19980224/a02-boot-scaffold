package com.a02.boot.framework.web.config.properties;

import lombok.AccessLevel;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * CORS 跨域配置属性
 */
@Data
@ConfigurationProperties(prefix = "a02.web.cors")
public class CorsProperties {

    /**
     * 是否启用 CORS
     */
    private boolean enabled = true;

    /**
     * 允许的源，默认允许所有
     */
    private List<String> allowedOrigins = List.of("*");

    /**
     * 允许的源模式（支持通配符）
     */
    private List<String> allowedOriginPatterns = List.of("*");

    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    private boolean allowedOriginsConfigured;

    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    private boolean allowedOriginPatternsConfigured;

    public void setAllowedOrigins(List<String> allowedOrigins) {
        this.allowedOrigins = allowedOrigins;
        this.allowedOriginsConfigured = true;
    }

    public void setAllowedOriginPatterns(List<String> allowedOriginPatterns) {
        this.allowedOriginPatterns = allowedOriginPatterns;
        this.allowedOriginPatternsConfigured = true;
    }

    public boolean hasConfiguredAllowedOrigins() {
        return allowedOriginsConfigured;
    }

    public boolean hasConfiguredAllowedOriginPatterns() {
        return allowedOriginPatternsConfigured;
    }

    /**
     * 允许的请求方法
     */
    private List<String> allowedMethods = List.of("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH");

    /**
     * 允许的请求头
     */
    private List<String> allowedHeaders = List.of("*");

    /**
     * 暴露的响应头
     */
    private List<String> exposedHeaders = List.of("*");

    /**
     * 是否允许携带凭证（Cookie）
     */
    private boolean allowCredentials = false;

    /**
     * 预检请求缓存时间（秒）
     */
    private long maxAge = 3600L;

    /**
     * 拦截路径
     */
    private String pathPattern = "/**";
}
