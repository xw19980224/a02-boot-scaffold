package com.a02.boot.framework.web.config;

import com.a02.boot.framework.web.exception.GlobalExceptionHandler;
import com.a02.boot.framework.web.log.aspect.LogAspect;
import com.a02.boot.framework.web.trace.TraceIdFilter;
import com.a02.boot.framework.web.trace.TraceIdTaskDecorator;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.task.TaskDecorator;

/**
 * Web 模块自动配置类
 */
@AutoConfiguration
@Import({GlobalExceptionHandler.class, LogAspect.class})
public class WebAutoConfiguration {

    /**
     * 注册 traceId 过滤器；应用可通过定义同类型 Bean 覆盖
     */
    @Bean
    @ConditionalOnMissingBean
    public TraceIdFilter traceIdFilter() {
        return new TraceIdFilter();
    }

    /**
     * 可选地为 Boot 任务执行器传递 traceId，已有自定义装饰器时由应用自行组合。
     */
    @Bean
    @ConditionalOnProperty(prefix = "a02.web.trace", name = "task-decorator-enabled", havingValue = "true")
    @ConditionalOnMissingBean(TaskDecorator.class)
    public TraceIdTaskDecorator traceIdTaskDecorator() {
        return new TraceIdTaskDecorator();
    }
}
