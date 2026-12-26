package com.a02.boot.framework.rabbitmq.config;

import com.a02.boot.framework.rabbitmq.core.EventPublisher;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * RabbitMQ 自动配置类
 */
@AutoConfiguration
@ConditionalOnClass({RabbitTemplate.class, ConnectionFactory.class})
public class RabbitMQAutoConfiguration {

    /**
     * JSON 消息转换器
     */
    @Bean
    @ConditionalOnMissingBean
    public MessageConverter jackson2JsonMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }

    /**
     * 创建默认发送模板。各监听器可分别指定转换器，没有唯一候选时保留模板自身的默认值。
     *
     * @param connectionFactory RabbitMQ 连接工厂
     * @param messageConverter 供 Spring 选择发送端转换器的提供者
     * @return 用于发送消息的模板
     */
    @Bean
    @ConditionalOnMissingBean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory,
                                         ObjectProvider<MessageConverter> messageConverter) {
        RabbitTemplate rabbitTemplate = new RabbitTemplate(connectionFactory);
        messageConverter.ifUnique(rabbitTemplate::setMessageConverter);
        return rabbitTemplate;
    }

    /**
     * 事件发布器
     */
    @Bean
    @ConditionalOnMissingBean
    public EventPublisher eventPublisher(RabbitTemplate rabbitTemplate,
                                         ObjectMapper objectMapper) {
        return new EventPublisher(rabbitTemplate, objectMapper);
    }
}
