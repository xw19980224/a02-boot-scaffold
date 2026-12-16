package com.a02.boot.framework.web.config;

import com.a02.boot.framework.web.config.properties.CorsProperties;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

import java.util.ArrayList;
import java.util.List;

/**
 * CORS 跨域自动配置
 */
@AutoConfiguration
@EnableConfigurationProperties(CorsProperties.class)
@ConditionalOnProperty(prefix = "a02.web.cors", name = "enabled", havingValue = "true", matchIfMissing = true)
public class CorsAutoConfiguration {

    @Bean
    public CorsFilter corsFilter(CorsProperties corsProperties) {
        CorsConfiguration config = new CorsConfiguration();

        // 设置允许的源
        applyAllowedOrigins(config, corsProperties);

        // 设置允许的方法
        config.setAllowedMethods(corsProperties.getAllowedMethods());

        // 设置允许的请求头
        config.setAllowedHeaders(corsProperties.getAllowedHeaders());

        // 设置暴露的响应头
        config.setExposedHeaders(corsProperties.getExposedHeaders());

        // 设置是否允许携带凭证
        config.setAllowCredentials(corsProperties.isAllowCredentials());

        // 设置预检请求缓存时间
        config.setMaxAge(corsProperties.getMaxAge());

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration(corsProperties.getPathPattern(), config);

        return new CorsFilter(source);
    }

    private void applyAllowedOrigins(CorsConfiguration config, CorsProperties corsProperties) {
        boolean hasConfiguredOrigins = corsProperties.hasConfiguredAllowedOrigins();
        boolean hasConfiguredPatterns = corsProperties.hasConfiguredAllowedOriginPatterns();

        if (!hasConfiguredOrigins && !hasConfiguredPatterns) {
            if (corsProperties.isAllowCredentials()) {
                // 当允许携带凭证时，不能使用 "*"，需要使用 allowedOriginPatterns
                config.setAllowedOriginPatterns(corsProperties.getAllowedOriginPatterns());
            } else {
                config.setAllowedOrigins(corsProperties.getAllowedOrigins());
            }
            return;
        }

        List<String> patterns = hasConfiguredPatterns && corsProperties.getAllowedOriginPatterns() != null
                ? new ArrayList<>(corsProperties.getAllowedOriginPatterns())
                : new ArrayList<>();

        if (hasConfiguredOrigins && corsProperties.getAllowedOrigins() != null) {
            List<String> origins = corsProperties.getAllowedOrigins();
            if (corsProperties.isAllowCredentials() && origins.contains(CorsConfiguration.ALL)) {
                List<String> exactOrigins = new ArrayList<>();
                for (String origin : origins) {
                    if (CorsConfiguration.ALL.equals(origin)) {
                        if (!patterns.contains(origin)) {
                            patterns.add(origin);
                        }
                    } else {
                        exactOrigins.add(origin);
                    }
                }
                if (!exactOrigins.isEmpty()) {
                    config.setAllowedOrigins(exactOrigins);
                }
            } else {
                config.setAllowedOrigins(origins);
            }
        }

        if (hasConfiguredPatterns || !patterns.isEmpty()) {
            config.setAllowedOriginPatterns(patterns);
        }
    }
}
