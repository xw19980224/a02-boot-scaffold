package com.a02.boot.framework.rabbitmq.config;

import com.a02.boot.framework.rabbitmq.core.EventPublisher;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.amqp.RabbitAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class RabbitConnectionSelectionTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withBean(ObjectMapper.class, () -> new ObjectMapper())
            .withConfiguration(AutoConfigurations.of(RabbitMQAutoConfiguration.class));

    @Test
    void noFactoryDoesNotRequireMessagingBeans() {
        runner.run(context -> assertThat(context).hasNotFailed()
                .doesNotHaveBean(RabbitTemplate.class)
                .doesNotHaveBean(EventPublisher.class));
    }

    @Test
    void twoFactoriesWithoutPrimaryDoNotSelectABroker() {
        runner.withConfiguration(AutoConfigurations.of(RabbitAutoConfiguration.class))
                .withBean("rabbitListenerContainerFactory", SimpleRabbitListenerContainerFactory.class,
                        SimpleRabbitListenerContainerFactory::new)
                .withBean("east", ConnectionFactory.class, () -> new CachingConnectionFactory())
                .withBean("west", ConnectionFactory.class, () -> new CachingConnectionFactory())
                .run(context -> assertThat(context).hasNotFailed()
                        .doesNotHaveBean(RabbitTemplate.class)
                        .doesNotHaveBean(EventPublisher.class));
    }

    @Test
    void twoFactoriesWithBootAmqpExcludedDoNotSelectABroker() {
        runner.withBean("east", ConnectionFactory.class, () -> new CachingConnectionFactory())
                .withBean("west", ConnectionFactory.class, () -> new CachingConnectionFactory())
                .run(context -> assertThat(context).hasNotFailed()
                        .doesNotHaveBean(RabbitTemplate.class)
                        .doesNotHaveBean(EventPublisher.class));
    }

    @Test
    void primaryFactoryIsUsedForTheFallbackTemplate() {
        runner.withBean("east", ConnectionFactory.class, () -> new CachingConnectionFactory())
                .withBean("west", ConnectionFactory.class, () -> new CachingConnectionFactory(),
                        definition -> definition.setPrimary(true))
                .run(context -> {
                    assertThat(context).hasSingleBean(RabbitTemplate.class).hasSingleBean(EventPublisher.class);
                    assertThat(context.getBean(RabbitTemplate.class).getConnectionFactory())
                            .isSameAs(context.getBean("west"));
                });
    }

    @Test
    void existingTemplateWithoutAFactoryBeanStillGetsAPublisher() {
        CachingConnectionFactory factory = new CachingConnectionFactory();
        try {
            RabbitTemplate custom = new RabbitTemplate(factory);
            runner.withBean("custom", RabbitTemplate.class, () -> custom)
                    .run(context -> {
                        assertThat(context).hasSingleBean(EventPublisher.class);
                        assertThat(context.getBean(RabbitTemplate.class)).isSameAs(custom);
                    });
        } finally {
            factory.destroy();
        }
    }

    @Test
    void bootDefaultStillHasJsonConversionAndPublisher() {
        runner.withConfiguration(AutoConfigurations.of(RabbitAutoConfiguration.class))
                .run(context -> {
                    assertThat(context).hasSingleBean(ConnectionFactory.class)
                            .hasSingleBean(RabbitTemplate.class).hasSingleBean(EventPublisher.class);
                    assertThat(context.getBean(RabbitTemplate.class).getMessageConverter())
                            .isInstanceOf(Jackson2JsonMessageConverter.class);
                });
    }
}
