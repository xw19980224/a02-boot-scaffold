package com.a02.boot.framework.kafka.config;

import org.apache.kafka.clients.admin.Admin;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnSingleCandidate;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.core.KafkaAdmin;

/**
 * 按需启用 Kafka 健康检查，沿用应用的 KafkaAdmin 连接配置。
 */
@AutoConfiguration(after = KafkaAutoConfiguration.class)
@ConditionalOnClass({HealthIndicator.class, KafkaAdmin.class, Admin.class})
@ConditionalOnProperty(prefix = "management.health.kafka", name = "enabled", havingValue = "true")
@ConditionalOnSingleCandidate(KafkaAdmin.class)
public class KafkaHealthAutoConfiguration {

    @Bean
    @ConditionalOnProperty(prefix = "a02.kafka", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(name = {"kafkaHealthIndicator", "kafkaHealthContributor"})
    KafkaHealthIndicator kafkaHealthIndicator(KafkaAdmin kafkaAdmin) {
        return new KafkaHealthIndicator(() -> Admin.create(kafkaAdmin.getConfigurationProperties()));
    }
}
