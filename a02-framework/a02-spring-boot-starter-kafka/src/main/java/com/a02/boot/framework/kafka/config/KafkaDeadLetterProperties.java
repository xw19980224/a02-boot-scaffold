package com.a02.boot.framework.kafka.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.Assert;

import java.time.Duration;

/**
 * Kafka 死信处理参数。
 *
 * @param enabled 是否启用，默认关闭
 * @param retries 首次消费失败后的重试次数，0 表示直接转发
 * @param interval 两次尝试之间的固定间隔
 */
@ConfigurationProperties("a02.kafka.dead-letter")
public record KafkaDeadLetterProperties(boolean enabled, @DefaultValue("2") int retries,
                                        @DefaultValue("1s") Duration interval) {

    public KafkaDeadLetterProperties {
        Assert.isTrue(retries >= 0, "a02.kafka.dead-letter.retries 不能为负数");
        Assert.isTrue(!interval.isNegative(), "a02.kafka.dead-letter.interval 不能为负数");
    }
}
