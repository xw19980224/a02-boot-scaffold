package com.a02.boot.framework.kafka.config;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.kafka.support.SendResult;

import java.nio.ByteBuffer;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class KafkaDeadLetterAutoConfigurationTest {

    private static final String ENABLED = "a02.kafka.dead-letter.enabled=true";
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(TestApplication.class);

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    static class TestApplication {
    }

    @Test
    void disabledByDefault() {
        runner.run(context -> assertThat(context).hasSingleBean(KafkaTemplate.class)
                .doesNotHaveBean(CommonErrorHandler.class));
    }

    @Test
    void honorsDisabledKafkaSwitch() {
        runner.withPropertyValues(ENABLED, "a02.kafka.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(CommonErrorHandler.class));
    }

    @Test
    void skipsAmbiguousTemplates() {
        runner.withPropertyValues(ENABLED)
                .withBean("first", KafkaTemplate.class, () -> mock(KafkaTemplate.class))
                .withBean("second", KafkaTemplate.class, () -> mock(KafkaTemplate.class))
                .run(context -> assertThat(context).doesNotHaveBean(CommonErrorHandler.class));
    }

    @Test
    void honorsApplicationHandler() {
        var custom = new DefaultErrorHandler();
        runner.withPropertyValues(ENABLED).withBean(CommonErrorHandler.class, () -> custom)
                .run(context -> assertThat(context.getBean(CommonErrorHandler.class)).isSameAs(custom));
    }

    @Test
    void leavesTransactionalRecoveryToSpringKafka() {
        runner.withPropertyValues(ENABLED, "spring.kafka.producer.transaction-id-prefix=orders-")
                .run(context -> assertThat(context).doesNotHaveBean(CommonErrorHandler.class));
    }

    @Test
    void rejectsNegativeRetryCounts() {
        runner.withPropertyValues(ENABLED, "a02.kafka.dead-letter.retries=-1")
                .run(context -> assertThat(context.getStartupFailure())
                        .hasRootCauseMessage("a02.kafka.dead-letter.retries 不能为负数"));
    }

    @Test
    void rejectsNegativeIntervals() {
        runner.withPropertyValues(ENABLED, "a02.kafka.dead-letter.interval=-1s")
                .run(context -> assertThat(context.getStartupFailure())
                        .hasRootCauseMessage("a02.kafka.dead-letter.interval 不能为负数"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void retriesTwiceThenForwardsOriginalRecordAndOffset() {
        KafkaTemplate<Object, Object> template = mock(KafkaTemplate.class);
        runner.withBean(KafkaTemplate.class, () -> template)
                .withPropertyValues(ENABLED, "a02.kafka.dead-letter.interval=0ms")
                .run(context -> {
                    var handler = context.getBean(CommonErrorHandler.class);
                    var record = new ConsumerRecord<>("orders", 2, 19L, "id-7", "payload");
                    var error = new IllegalStateException("order unavailable");
                    assertThat(handler.handleOne(error, record, null, null)).isFalse();
                    assertThat(handler.handleOne(error, record, null, null)).isFalse();
                    verify(template, never()).send(any(ProducerRecord.class));

                    when(template.send(any(ProducerRecord.class)))
                            .thenReturn(CompletableFuture.completedFuture(mock(SendResult.class)));
                    assertThat(handler.handleOne(error, record, null, null)).isTrue();

                    var captor = ArgumentCaptor.forClass(ProducerRecord.class);
                    verify(template).send(captor.capture());
                    ProducerRecord<?, ?> sent = captor.getValue();
                    assertThat(sent.topic()).isEqualTo("orders-dlt");
                    assertThat(sent.partition()).isEqualTo(2);
                    assertThat(sent.key()).isEqualTo("id-7");
                    assertThat(sent.value()).isEqualTo("payload");
                    var offset = sent.headers().lastHeader(KafkaHeaders.DLT_ORIGINAL_OFFSET);
                    assertThat(ByteBuffer.wrap(offset.value()).getLong()).isEqualTo(19L);
                });
    }

    @Test
    @SuppressWarnings("unchecked")
    void failedDeliveryDoesNotMarkTheRecordRecovered() {
        KafkaTemplate<Object, Object> template = mock(KafkaTemplate.class);
        when(template.send(any(ProducerRecord.class)))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("send failed")));
        runner.withBean(KafkaTemplate.class, () -> template)
                .withPropertyValues(ENABLED, "a02.kafka.dead-letter.retries=0")
                .run(context -> {
                    var handler = context.getBean(CommonErrorHandler.class);
                    var record = new ConsumerRecord<>("orders", 0, 1L, "id-1", "payload");
                    assertThat(handler.handleOne(new RuntimeException(), record, null, null)).isFalse();
                    verify(template).send(any(ProducerRecord.class));
                });
    }

    @Test
    @SuppressWarnings("unchecked")
    void doesNotForwardADeadLetterAgain() {
        KafkaTemplate<Object, Object> template = mock(KafkaTemplate.class);
        runner.withBean(KafkaTemplate.class, () -> template)
                .withPropertyValues(ENABLED, "a02.kafka.dead-letter.retries=0")
                .run(context -> {
                    var handler = context.getBean(CommonErrorHandler.class);
                    var record = new ConsumerRecord<>("orders-dlt", 1, 2L, "id-2", "payload");
                    assertThat(handler.handleOne(new RuntimeException(), record, null, null)).isFalse();
                    verify(template, never()).send(any(ProducerRecord.class));
                });
    }
}
