package com.a02.boot.framework.rabbitmq.core;

import com.a02.boot.framework.rabbitmq.config.RabbitMQAutoConfiguration;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.SimpleMessageConverter;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class EventPublisherTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private final RecordingTemplate template = new RecordingTemplate();
    private final EventPublisher publisher = new EventPublisher(template, mapper);

    EventPublisherTest() {
        template.setMessageConverter(new RabbitMQAutoConfiguration().jackson2JsonMessageConverter(mapper));
    }

    @Test
    void bothEventOverloadsCarryTheSameIdWithoutChangingBodyOrExpiration() throws Exception {
        var event = new BaseEvent.EventMessage<>("order-42", null, "paid");
        publisher.publish("orders", mapper.writeValueAsString(event));
        var previousBody = template.sent.getBody();
        assertNull(template.sent.getMessageProperties().getMessageId());

        publisher.publish("orders", event);
        assertEquals("orders", template.routingKey);
        assertEquals("order-42", template.sent.getMessageProperties().getMessageId());
        assertNull(template.sent.getMessageProperties().getExpiration());
        assertArrayEquals(previousBody, template.sent.getBody());

        publisher.publish("orders", event, 30000);
        assertEquals("order-42", template.sent.getMessageProperties().getMessageId());
        assertEquals("30000", template.sent.getMessageProperties().getExpiration());
        assertArrayEquals(previousBody, template.sent.getBody());
    }

    @Test
    void countsUtf8BytesAndDoesNotTruncateLongIds() {
        String limit = "单".repeat(85);
        publisher.publish("orders", new BaseEvent.EventMessage<>(limit, null, "paid"));
        assertEquals(limit, template.sent.getMessageProperties().getMessageId());
        for (String id : new String[]{null, "", "  ", limit + "a"}) {
            template.sent = null;
            publisher.publish("orders", new BaseEvent.EventMessage<>(id, null, "paid"), 5000);
            assertNotNull(template.sent);
            assertNull(template.sent.getMessageProperties().getMessageId());
            assertEquals("5000", template.sent.getMessageProperties().getExpiration());
        }
    }

    @Test
    void preservesMessageIdProvidedByConverter() {
        var converter = new SimpleMessageConverter();
        converter.setCreateMessageIds(true);
        template.setMessageConverter(converter);
        publisher.publish("orders", new BaseEvent.EventMessage<>("order-42", null, "paid"));
        assertNotNull(template.convertedId);
        assertEquals(template.convertedId, template.sent.getMessageProperties().getMessageId());
    }

    @Test
    void rawTextWithAnIdIsNotInterpretedAsAnEvent() {
        publisher.publish("orders", "{\"id\":\"order-42\"}", 5000);
        assertNull(template.sent.getMessageProperties().getMessageId());
        assertEquals("5000", template.sent.getMessageProperties().getExpiration());
    }

    // 保留 RabbitTemplate 的消息转换和后处理，只在真正访问 broker 之前截获消息。
    private static class RecordingTemplate extends RabbitTemplate {
        private String routingKey;
        private String convertedId;
        private Message sent;

        @Override
        protected Message convertMessageIfNecessary(Object object) {
            Message message = super.convertMessageIfNecessary(object);
            convertedId = message.getMessageProperties().getMessageId();
            return message;
        }

        @Override
        public void send(String exchange, String routingKey, Message message, CorrelationData correlationData) {
            this.routingKey = routingKey;
            this.sent = message;
        }
    }
}
