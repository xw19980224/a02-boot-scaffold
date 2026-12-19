package com.a02.boot.framework.kafka.config;

import org.apache.kafka.common.TopicPartition;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnSingleCandidate;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.transaction.KafkaAwareTransactionManager;
import org.springframework.util.backoff.FixedBackOff;

/**
 * 为非事务监听器提供可选的死信处理，沿用 Spring Boot 的监听容器与 KafkaTemplate。
 */
@AutoConfiguration(after = KafkaAutoConfiguration.class)
@ConditionalOnClass({KafkaTemplate.class, DefaultErrorHandler.class})
@ConditionalOnProperty(prefix = "a02.kafka", name = "enabled", havingValue = "true", matchIfMissing = true)
@ConditionalOnProperty(prefix = "a02.kafka.dead-letter", name = "enabled", havingValue = "true")
@ConditionalOnSingleCandidate(KafkaTemplate.class)
@ConditionalOnMissingBean({CommonErrorHandler.class, KafkaAwareTransactionManager.class})
@EnableConfigurationProperties(KafkaDeadLetterProperties.class)
public class KafkaDeadLetterAutoConfiguration {

    private static final String SUFFIX = "-dlt";

    @Bean
    DefaultErrorHandler kafkaDeadLetterErrorHandler(KafkaTemplate<?, ?> template,
                                                    KafkaDeadLetterProperties properties) {
        var recoverer = new DeadLetterPublishingRecoverer(template, (record, exception) -> {
            // 通配订阅误消费死信时保留失败，避免生成 orders-dlt-dlt 等级联主题。
            if (record.topic().endsWith(SUFFIX)) {
                throw new IllegalStateException("不能再次转发死信主题 " + record.topic());
            }
            return new TopicPartition(record.topic() + SUFFIX, record.partition());
        });
        // 不让 recoverer 在目标分区缺失时改由生产者任选分区，保留原分区并让发送失败。
        recoverer.setVerifyPartition(false);
        recoverer.setFailIfSendResultIsError(true);
        return new DefaultErrorHandler(recoverer,
                new FixedBackOff(properties.interval().toMillis(), properties.retries()));
    }
}
