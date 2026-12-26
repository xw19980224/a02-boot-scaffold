package com.a02.boot.framework.rabbitmq.config;

import com.a02.boot.framework.rabbitmq.core.EventPublisher;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.amqp.support.converter.SimpleMessageConverter;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.amqp.RabbitAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class RabbitMQAutoConfigurationTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(RabbitAutoConfiguration.class, RabbitMQAutoConfiguration.class))
            .withBean(ObjectMapper.class, ObjectMapper::new)
            .withBean(ConnectionFactory.class, () -> mock(ConnectionFactory.class));

    @Test
    void keepsTheTemplateDefaultWhenConvertersAreForIndividualListeners() {
        runner.withBean("orders", MessageConverter.class, Jackson2JsonMessageConverter::new)
                .withBean("invoices", MessageConverter.class, SimpleMessageConverter::new)
                .run(context -> {
                    assertThat(context).hasNotFailed().hasSingleBean(RabbitTemplate.class)
                            .hasSingleBean(EventPublisher.class);
                    assertThat(context.getBean(RabbitTemplate.class).getMessageConverter())
                            .isInstanceOf(SimpleMessageConverter.class)
                            .isNotSameAs(context.getBean("invoices"));
                });
    }

    @Test
    void usesThePrimaryConverter() {
        runner.withBean("orders", MessageConverter.class, Jackson2JsonMessageConverter::new)
                .withBean("invoices", MessageConverter.class, SimpleMessageConverter::new, bean -> bean.setPrimary(true))
                .run(context -> assertThat(context.getBean(RabbitTemplate.class).getMessageConverter())
                        .isSameAs(context.getBean("invoices")));
    }

    @Test
    void keepsTheStarterJsonConverterByDefault() {
        runner.run(context -> assertThat(context.getBean(RabbitTemplate.class).getMessageConverter())
                .isSameAs(context.getBean(Jackson2JsonMessageConverter.class)));
    }

    @Test
    void usesTheOnlyCustomConverter() {
        runner.withBean("orders", MessageConverter.class, SimpleMessageConverter::new)
                .run(context -> assertThat(context.getBean(RabbitTemplate.class).getMessageConverter())
                        .isSameAs(context.getBean("orders")));
    }

    @Test
    void keepsTheExistingParameterNameMatch() {
        runner.withBean("orders", MessageConverter.class, Jackson2JsonMessageConverter::new)
                .withBean("messageConverter", MessageConverter.class, SimpleMessageConverter::new)
                .run(context -> assertThat(context.getBean(RabbitTemplate.class).getMessageConverter())
                        .isSameAs(context.getBean("messageConverter")));
    }
}
