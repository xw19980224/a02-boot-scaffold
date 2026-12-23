package com.a02.boot.framework.rabbitmq.core;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * MQ消息发送
 */
@Slf4j
@RequiredArgsConstructor
public class EventPublisher {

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
     * 仅在当前 Spring 同步事务提交后调用 {@link #publish(String, String)}。
     * 事务回滚或回滚到登记前的保存点时丢弃消息。发送失败只记日志，不能撤销已提交的业务数据；
     * 若需要可靠投递，请使用事务发件箱等持久化方案。
     *
     * @param topic 路由键
     * @param message 消息内容
     * @throws IllegalStateException 当前线程没有开启事务同步的实际事务
     */
    public void publishAfterCommit(String topic, String message) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || !TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("publishAfterCommit 需要启用事务同步的 Spring 事务");
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            private final Set<Object> laterSavepoints = Collections.newSetFromMap(new IdentityHashMap<>());
            private boolean discarded;

            @Override
            public void savepoint(Object savepoint) {
                laterSavepoints.add(savepoint);
            }

            @Override
            public void savepointRollback(Object savepoint) {
                // 登记之后才创建的保存点回滚时，保留这条消息。
                if (!laterSavepoints.contains(savepoint)) {
                    discarded = true;
                }
            }

            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_COMMITTED && !discarded) {
                    publish(topic, message);
                }
            }
        });
    }

    public void publish(String topic, BaseEvent.EventMessage<?> eventMessage, long delayTimes) {
        try {
            String data = objectMapper.writeValueAsString(eventMessage);
            publish(topic, data, delayTimes);
        } catch (Exception e) {
            log.error("序列化延迟MQ消息失败 topic:{} eventMessage:{} delayTimes:{}",
                    topic, eventMessage, delayTimes, e);
        }
    }

    public void publish(String topic, String eventMessage, long delayTimes) {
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
}
