package com.a02.boot.framework.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class KafkaClasspathTest {

    @Test
    void standaloneConsumerStartsWithoutWebServerAndKeepsJsonSupport() throws Exception {
        // 不指定应用类型，由 Spring Boot 根据本模块的真实类路径推断。
        SpringApplication application = new SpringApplication(ConsumerConfiguration.class);
        assertThat(application.getWebApplicationType()).isEqualTo(WebApplicationType.NONE);

        // 仅验证自动配置，不创建主题或收发消息。
        try (var context = application.run("--spring.kafka.admin.auto-create=false")) {
            assertThat(context.getBeansOfType(KafkaTemplate.class)).isNotEmpty();
            ObjectMapper mapper = context.getBean(ObjectMapper.class);
            LocalDateTime timestamp = LocalDateTime.of(2025, 3, 4, 12, 30);
            String json = mapper.writeValueAsString(timestamp);
            assertThat(mapper.readValue(json, LocalDateTime.class)).isEqualTo(timestamp);
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    static class ConsumerConfiguration {
    }
}
