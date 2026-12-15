package com.a02.boot.framework.kafka.config;

import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.DescribeClusterOptions;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;

import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

/** 只查询集群元数据，不读写业务消息，也不缓存上一次检查的结果。 */
final class KafkaHealthIndicator implements HealthIndicator, DisposableBean {

    private static final int TIMEOUT_MS = 2000;
    private final Supplier<Admin> factory;
    private Admin admin;
    private boolean closed;

    KafkaHealthIndicator(Supplier<Admin> factory) {
        this.factory = factory;
    }

    @Override
    public Health health() {
        try {
            var options = new DescribeClusterOptions().timeoutMs(TIMEOUT_MS);
            var nodes = client().describeCluster(options).nodes().get(TIMEOUT_MS, TimeUnit.MILLISECONDS);
            return (nodes.isEmpty() ? Health.down() : Health.up())
                    .withDetail("brokerCount", nodes.size()).build();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Health.down().withDetail("reason", "interrupted").build();
        } catch (TimeoutException e) {
            return Health.down().withDetail("reason", "timeout").build();
        } catch (ExecutionException | RuntimeException e) {
            // 异常消息可能含连接地址或配置，不放入健康端点。
            Throwable cause = e instanceof ExecutionException ? e.getCause() : e;
            boolean timeout = cause instanceof org.apache.kafka.common.errors.TimeoutException;
            return Health.down().withDetail("reason", timeout ? "timeout" : "unavailable").build();
        }
    }

    private synchronized Admin client() {
        if (closed) {
            throw new IllegalStateException("Kafka health indicator is closed");
        }
        if (admin == null) {
            admin = factory.get();
        }
        return admin;
    }

    @Override
    public synchronized void destroy() {
        closed = true;
        if (admin != null) {
            admin.close(Duration.ZERO);
            admin = null;
        }
    }
}
