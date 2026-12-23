package com.a02.boot.framework.rabbitmq.core;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.nio.charset.StandardCharsets;

/**
 * MQ 消息发送。发送事件时，如果转换器未设置 AMQP messageId，则沿用事件 ID。
 * 使用有状态重试时，调用方应为每个事件提供唯一、稳定且不超过 255 个 UTF-8 字节的 ID。
 */
@Slf4j
@RequiredArgsConstructor
public class EventPublisher {

    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    public void publish(String topic, BaseEvent.EventMessage<?> eventMessage) {
        publishEvent(topic, eventMessage, null);
    }

    public void publish(String topic, String message) {
        try {
            rabbitTemplate.convertAndSend(topic, message);
            log.info("发送MQ消息 topic:{} message:{}", topic, message);
        } catch (Exception e) {
            log.error("发送MQ消息失败 topic:{} message:{}", topic, message, e);
        }
    }

    public void publish(String topic, BaseEvent.EventMessage<?> eventMessage, long delayTimes) {
        publishEvent(topic, eventMessage, delayTimes);
    }

    private void publishEvent(String topic, BaseEvent.EventMessage<?> eventMessage, Long delayTimes) {
        String data;
        String eventId;
        try {
            data = objectMapper.writeValueAsString(eventMessage);
            eventId = eventMessage == null ? null : eventMessage.getId();
        } catch (Exception e) {
            log.error("序列化MQ消息失败 topic:{} eventMessage:{} delayTimes:{}",
                    topic, eventMessage, delayTimes, e);
            return;
        }
        send(topic, data, eventId, delayTimes);
    }

    public void publish(String topic, String eventMessage, long delayTimes) {
        send(topic, eventMessage, null, delayTimes);
    }

    private void send(String topic, String eventMessage, String eventId, Long delayTimes) {
        try {
            rabbitTemplate.convertAndSend(topic, eventMessage, message -> {
                MessageProperties properties = message.getMessageProperties();
                // AMQP shortstr 最多 255 字节。超长 ID 不截断，避免不同事件共用重试键。
                if (properties.getMessageId() == null && eventId != null && eventId.length() <= 255
                        && !eventId.isBlank()
                        && eventId.getBytes(StandardCharsets.UTF_8).length <= 255) {
                    properties.setMessageId(eventId);
                }
                if (delayTimes != null) {
                    properties.setExpiration(delayTimes.toString());
                }
                return message;
            });
            if (delayTimes == null) {
                log.info("发送MQ消息 topic:{} message:{}", topic, eventMessage);
            } else {
                log.info("发送MQ消息 topic:{} message:{} delayTimes:{}", topic, eventMessage, delayTimes);
            }
        } catch (Exception e) {
            log.error("发送MQ消息失败 topic:{} message:{}", topic, eventMessage, e);
        }
    }
}
