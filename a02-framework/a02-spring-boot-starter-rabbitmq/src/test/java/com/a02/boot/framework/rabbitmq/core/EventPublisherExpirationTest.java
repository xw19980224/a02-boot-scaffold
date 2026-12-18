package com.a02.boot.framework.rabbitmq.core;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EventPublisherExpirationTest {

    private final RecordingTemplate template = new RecordingTemplate();
    private final EventPublisher publisher = new EventPublisher(template, new ObjectMapper());
    private final BaseEvent.EventMessage<String> event = new BaseEvent.EventMessage<>("1", null, "created");

    @ParameterizedTest
    @ValueSource(longs = {Long.MIN_VALUE, -1, 315_360_000_001L, Long.MAX_VALUE})
    void rejectsInvalidExpirationBeforeSending(long millis) {
        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> publisher.publish("orders", "created", millis)),
                () -> assertThrows(IllegalArgumentException.class, () -> publisher.publish("orders", event, millis)),
                () -> assertEquals(0, template.sends)
        );
    }

    @ParameterizedTest
    @ValueSource(longs = {0, 1500, 315_360_000_000L})
    void preservesExpirationInMilliseconds(long millis) {
        publisher.publish("orders", "created", millis);
        assertEquals(1, template.sends);
        assertEquals(Long.toString(millis), template.expiration);

        publisher.publish("orders", event, millis);
        assertEquals(2, template.sends);
        assertEquals(Long.toString(millis), template.expiration);
    }

    private static class RecordingTemplate extends RabbitTemplate {
        private int sends;
        private String expiration;

        @Override
        public void convertAndSend(String routingKey, Object body, MessagePostProcessor processor) {
            sends++;
            Message message = processor.postProcessMessage(new Message(new byte[0]));
            expiration = message.getMessageProperties().getExpiration();
        }
    }
}
