package com.a02.boot.framework.rabbitmq.config;

import com.a02.boot.framework.rabbitmq.core.EventPublisher;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.amqp.RabbitAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class EventPublisherAutoConfigurationTest {

    private final ConnectionFactory factory = mock(ConnectionFactory.class);
    private final RabbitTemplate orders = mock(RabbitTemplate.class);
    private final RabbitTemplate billing = mock(RabbitTemplate.class);
    private final ApplicationContextRunner boot = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(RabbitAutoConfiguration.class))
            .withBean(ConnectionFactory.class, () -> factory)
            .withBean(ObjectMapper.class, () -> new ObjectMapper());
    private final ApplicationContextRunner starter = boot
            .withConfiguration(AutoConfigurations.of(RabbitMQAutoConfiguration.class));

    @AfterEach
    void noBrokerConnection() {
        verify(factory, never()).createConnection();
    }

    @Test
    void autoConfiguresTemplateAndPublisherByDefault() {
        starter.run(context -> {
            assertThat(context).hasSingleBean(RabbitTemplate.class).hasSingleBean(EventPublisher.class);
            assertThat(context.getBean(RabbitTemplate.class).getConnectionFactory()).isSameAs(factory);
        });
    }

    @Test
    void usesTheOnlyApplicationTemplate() {
        starter.withBean("orders", RabbitTemplate.class, () -> orders).run(context -> {
            assertThat(context).hasSingleBean(RabbitTemplate.class).hasSingleBean(EventPublisher.class);
            context.getBean(EventPublisher.class).publish("placed", "demo");
            verify(orders).convertAndSend("placed", "demo");
        });
    }

    @Test
    void bootAloneAcceptsTwoTemplatesWithoutAPrimary() {
        withTwoTemplates(boot).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBeansOfType(RabbitTemplate.class)).containsOnlyKeys("orders", "billing");
        });
    }

    @Test
    void backsOffWhenNeitherTemplateIsPrimary() {
        withTwoTemplates(starter).run(context -> {
            assertThat(context).hasNotFailed().doesNotHaveBean(EventPublisher.class);
            assertThat(context.getBeansOfType(RabbitTemplate.class)).containsOnlyKeys("orders", "billing");
        });
    }

    @Test
    void sendsThroughThePrimaryTemplate() {
        starter.withBean("orders", RabbitTemplate.class, () -> orders)
                .withBean("billing", RabbitTemplate.class, () -> billing, bean -> bean.setPrimary(true))
                .run(context -> {
                    assertThat(context).hasSingleBean(EventPublisher.class);
                    context.getBean(EventPublisher.class).publish("paid", "demo");
                    verify(billing).convertAndSend("paid", "demo");
                    verify(orders, never()).convertAndSend("paid", "demo");
                });
    }

    @Test
    void preservesTheApplicationPublisher() {
        EventPublisher custom = new EventPublisher(orders, new ObjectMapper());
        starter.withBean("customPublisher", EventPublisher.class, () -> custom).run(context -> {
            assertThat(context).hasSingleBean(EventPublisher.class);
            assertThat(context.getBean(EventPublisher.class)).isSameAs(custom);
        });
    }

    private ApplicationContextRunner withTwoTemplates(ApplicationContextRunner runner) {
        return runner.withBean("orders", RabbitTemplate.class, () -> orders)
                .withBean("billing", RabbitTemplate.class, () -> billing);
    }
}
