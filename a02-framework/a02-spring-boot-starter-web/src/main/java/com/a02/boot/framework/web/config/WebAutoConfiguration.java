package com.a02.boot.framework.web.config;

import com.a02.boot.framework.web.exception.GlobalExceptionHandler;
import com.a02.boot.framework.web.log.aspect.LogAspect;
import com.a02.boot.framework.web.trace.TraceIdFilter;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/**
 * Web 模块自动配置类
 */
@AutoConfiguration
@Import(GlobalExceptionHandler.class)
public class WebAutoConfiguration {

    // 仅在应用未提供日志切面时导入，保留原来的 Bean 名称。
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnMissingBean(LogAspect.class)
    @Import(LogAspect.class)
    static class DefaultLogAspectConfiguration {
    }

    /**
     * 注册 traceId 过滤器；应用可通过定义同类型 Bean 覆盖
     */
    @Bean
    @ConditionalOnMissingBean
    public TraceIdFilter traceIdFilter() {
        return new TraceIdFilter();
    }
}
