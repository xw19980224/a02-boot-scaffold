package com.a02.boot.framework.rabbitmq.core;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

/**
 * MQ消息发送
 */
@Slf4j
@RequiredArgsConstructor
public class EventPublisher {

    // RabbitMQ rabbit_misc:check_expiry/1 对消息 TTL 的限制（10 × 365 天）。
    private static final long MAX_TTL_MILLIS = 315_360_000_000L;

    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    public void publish(String topic, BaseEvent.EventMessage<?> eventMessage) {
        try {
            String data = objectMapper.writeValueAsString(eventMessage);
            publish(topic, data);
        } catch (Exception e) {
            log.error("序列化MQ消息失败 topic:{} eventMessage:{}", topic, eventMessage, e);
        }
    }

    public void publish(String topic, String message) {
        try {
            rabbitTemplate.convertAndSend(topic, message);
            log.info("发送MQ消息 topic:{} message:{}", topic, message);
        } catch (Exception e) {
            log.error("发送MQ消息失败 topic:{} message:{}", topic, message, e);
        }
    }

    /**
     * 发送带过期时间的事件。延迟投递还需要队列和死信路由配合。
     *
     * @param topic 路由键
     * @param eventMessage 事件
     * @param delayTimes 消息 TTL（毫秒），允许为 0
     * @throws IllegalArgumentException TTL 超出 [0, 315360000000] 时抛出
     */
    public void publish(String topic, BaseEvent.EventMessage<?> eventMessage, long delayTimes) {
        checkExpiration(delayTimes);
        try {
            String data = objectMapper.writeValueAsString(eventMessage);
            publish(topic, data, delayTimes);
        } catch (Exception e) {
            log.error("序列化延迟MQ消息失败 topic:{} eventMessage:{} delayTimes:{}",
                    topic, eventMessage, delayTimes, e);
        }
    }

    /**
     * 发送带过期时间的文本。TTL 为 0 时，无法立即投递的消息会过期。
     *
     * @param topic 路由键
     * @param eventMessage 消息文本
     * @param delayTimes 消息 TTL（毫秒），允许为 0
     * @throws IllegalArgumentException TTL 超出 [0, 315360000000] 时抛出
     */
    public void publish(String topic, String eventMessage, long delayTimes) {
        checkExpiration(delayTimes);
        try {
            rabbitTemplate.convertAndSend(topic, eventMessage, message -> {
                message.getMessageProperties().setExpiration(String.valueOf(delayTimes));
                return message;
            });
            log.info("发送MQ消息 topic:{} message:{} delayTimes:{}", topic, eventMessage, delayTimes);
        } catch (Exception e) {
            log.error("发送MQ消息失败 topic:{} message:{}", topic, eventMessage, e);
        }
    }

    private static void checkExpiration(long delayTimes) {
        if (delayTimes < 0 || delayTimes > MAX_TTL_MILLIS) {
            throw new IllegalArgumentException("delayTimes 必须在 0 到 " + MAX_TTL_MILLIS + " 毫秒之间: " + delayTimes);
        }
    }
}
