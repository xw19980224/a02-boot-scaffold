package com.a02.boot.framework.kafka.config;

import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.DescribeClusterOptions;
import org.apache.kafka.clients.admin.DescribeClusterResult;
import org.apache.kafka.common.KafkaFuture;
import org.apache.kafka.common.Node;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.actuate.health.Status;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.kafka.core.KafkaAdmin;

import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KafkaHealthAutoConfigurationTest {

    private static final String ENABLED = "management.health.kafka.enabled=true";
    private final ApplicationContextRunner runner = new ApplicationContextRunner().withConfiguration(
            AutoConfigurations.of(KafkaAutoConfiguration.class, KafkaHealthAutoConfiguration.class));
    @Mock
    private Admin admin;
    @Mock
    private DescribeClusterResult result;
    @Mock
    private KafkaFuture<Collection<Node>> nodes;

    @Test
    void requiresExplicitOptInAndRespectsTheStarterSwitch() {
        runner.run(ctx -> assertThat(ctx).doesNotHaveBean("kafkaHealthIndicator"));
        runner.withPropertyValues(ENABLED).run(ctx -> assertThat(ctx).hasSingleBean(KafkaHealthIndicator.class));
        runner.withPropertyValues(ENABLED, "a02.kafka.enabled=false")
                .run(ctx -> assertThat(ctx).doesNotHaveBean("kafkaHealthIndicator"));
    }

    @Test
    void worksWithoutActuatorAndBacksOffForACustomIndicator() {
        runner.withPropertyValues(ENABLED).withClassLoader(new FilteredClassLoader("org.springframework.boot.actuate"))
                .run(ctx -> assertThat(ctx).hasNotFailed().doesNotHaveBean("kafkaHealthIndicator"));
        HealthIndicator custom = () -> Health.unknown().build();
        runner.withPropertyValues(ENABLED).withBean("kafkaHealthIndicator", HealthIndicator.class, () -> custom)
                .run(ctx -> assertThat(ctx.getBean(HealthIndicator.class)).isSameAs(custom));
    }

    @Test
    void doesNotGuessWhichClusterToCheck() {
        var enabled = new ApplicationContextRunner().withPropertyValues(ENABLED)
                .withConfiguration(AutoConfigurations.of(KafkaHealthAutoConfiguration.class));
        enabled.run(ctx -> assertThat(ctx).doesNotHaveBean("kafkaHealthIndicator"));
        enabled.withBean("first", KafkaAdmin.class, () -> mock(KafkaAdmin.class))
                .withBean("second", KafkaAdmin.class, () -> mock(KafkaAdmin.class))
                .run(ctx -> assertThat(ctx).hasNotFailed().doesNotHaveBean("kafkaHealthIndicator"));
    }

    @Test
    void reusesTheClientButRefreshesTheStatusAndClosesOnce() throws Exception {
        when(admin.describeCluster(any(DescribeClusterOptions.class))).thenReturn(result);
        when(result.nodes()).thenReturn(nodes);
        when(nodes.get(2000, TimeUnit.MILLISECONDS))
                .thenReturn(List.of())
                .thenThrow(new TimeoutException())
                .thenThrow(new ExecutionException(new org.apache.kafka.common.errors.TimeoutException("private-address")))
                .thenThrow(new ExecutionException(new IllegalStateException("private-address")))
                .thenReturn(List.of(new Node(1, "localhost", 9092)));
        AtomicInteger created = new AtomicInteger();
        var indicator = new KafkaHealthIndicator(() -> {
            created.incrementAndGet();
            return admin;
        });
        assertThat(created).hasValue(0);
        assertThat(indicator.health()).isEqualTo(Health.down().withDetail("brokerCount", 0).build());
        assertThat(indicator.health()).isEqualTo(Health.down().withDetail("reason", "timeout").build());
        assertThat(indicator.health()).isEqualTo(Health.down().withDetail("reason", "timeout").build());
        assertThat(indicator.health()).isEqualTo(Health.down().withDetail("reason", "unavailable").build());
        assertThat(indicator.health()).isEqualTo(Health.up().withDetail("brokerCount", 1).build());
        indicator.destroy();
        indicator.destroy();
        assertThat(indicator.health().getStatus()).isEqualTo(Status.DOWN);
        assertThat(created).hasValue(1);
        verify(admin, times(5)).describeCluster(argThat(o -> Integer.valueOf(2000).equals(o.timeoutMs())));
        verify(admin).close(Duration.ZERO);
    }

    @Test
    void restoresTheInterruptFlag() throws Exception {
        when(admin.describeCluster(any(DescribeClusterOptions.class))).thenReturn(result);
        when(result.nodes()).thenReturn(nodes);
        when(nodes.get(2000, TimeUnit.MILLISECONDS)).thenThrow(new InterruptedException());
        var indicator = new KafkaHealthIndicator(() -> admin);
        try {
            assertThat(indicator.health().getStatus()).isEqualTo(Status.DOWN);
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally {
            Thread.interrupted();
            indicator.destroy();
        }
    }
}
