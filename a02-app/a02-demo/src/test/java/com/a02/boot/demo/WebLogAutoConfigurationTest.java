package com.a02.boot.demo;

import com.a02.boot.framework.web.config.WebAutoConfiguration;
import com.a02.boot.framework.web.exception.GlobalExceptionHandler;
import com.a02.boot.framework.web.log.annotation.WebLog;
import com.a02.boot.framework.web.log.aspect.LogAspect;
import com.a02.boot.framework.web.log.event.WebLogEvent;
import com.a02.boot.framework.web.trace.TraceIdFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class WebLogAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withAllowBeanDefinitionOverriding(false)
            .withConfiguration(AutoConfigurations.of(WebAutoConfiguration.class, AopAutoConfiguration.class))
            .withBean(ObjectMapper.class, ObjectMapper::new)
            .withBean(Endpoint.class);

    @Test
    void registersOneDefaultAspect() {
        assertSingleEvent(runner, LogAspect.class.getName());
    }

    @Test
    void keepsTheApplicationAspectWithoutLoggingTwice() {
        assertSingleEvent(runner.withUserConfiguration(CustomLogConfiguration.class), "customLogAspect");
    }

    private void assertSingleEvent(ApplicationContextRunner contextRunner, String aspectName) {
        contextRunner.run(context -> {
            List<WebLogEvent> events = new ArrayList<>();
            context.addApplicationListener(event -> {
                if (event instanceof WebLogEvent webLogEvent) {
                    events.add(webLogEvent);
                }
            });
            context.getBean(Endpoint.class).create();
            assertThat(events).hasSize(1);
            assertThat(context).hasSingleBean(LogAspect.class)
                    .hasSingleBean(TraceIdFilter.class).hasSingleBean(GlobalExceptionHandler.class);
            assertThat(context.getBean(LogAspect.class)).isSameAs(context.getBean(aspectName));
        });
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class CustomLogConfiguration {
        @Bean
        LogAspect customLogAspect(ObjectMapper mapper, ApplicationEventPublisher publisher) {
            return new LogAspect(mapper, publisher);
        }
    }

    static class Endpoint {
        @WebLog(title = "创建订单")
        public void create() {
        }
    }
}
