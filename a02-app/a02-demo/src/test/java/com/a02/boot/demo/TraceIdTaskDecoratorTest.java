package com.a02.boot.demo;

import com.a02.boot.framework.web.config.WebAutoConfiguration;
import com.a02.boot.framework.web.trace.TraceIdFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.task.TaskExecutionAutoConfiguration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.core.task.TaskDecorator;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.EnableAsync;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static com.a02.boot.framework.common.constants.CommonConstants.TRACE_ID;
import static com.a02.boot.framework.common.constants.CommonConstants.TRACE_ID_HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TraceIdTaskDecoratorTest {

    private static final String ENABLED = "a02.web.trace.task-decorator-enabled=true";
    private final Map<String, String> original = MDC.getCopyOfContextMap();
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(WebAutoConfiguration.class, TaskExecutionAutoConfiguration.class))
            .withBean(ObjectMapper.class, ObjectMapper::new)
            .withUserConfiguration(AsyncTestConfig.class)
            .withPropertyValues("spring.task.execution.pool.core-size=1", "spring.task.execution.pool.max-size=1");

    @AfterEach
    void restoreMdc() {
        if (original == null) {
            MDC.clear();
        } else {
            MDC.setContextMap(original);
        }
    }

    @Test
    void disabledByDefault() {
        runner.run(context -> {
            assertThat(context).doesNotHaveBean(TaskDecorator.class);
            MDC.put(TRACE_ID, "request");
            assertThat(context.getBean(Worker.class).read().get(5, TimeUnit.SECONDS).traceId()).isNull();
        });
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "order-17")
    void asyncWorkerSeesOnlyTheResponseTraceIdAndCanBeReused(String incoming) {
        runner.withPropertyValues(ENABLED).run(context -> {
            Worker worker = context.getBean(Worker.class);
            MockHttpServletRequest request = new MockHttpServletRequest();
            if (incoming != null) {
                request.addHeader(TRACE_ID_HEADER, incoming);
            }
            MockHttpServletResponse response = new MockHttpServletResponse();
            MDC.put("other", "caller-only");
            AtomicReference<CompletableFuture<Snapshot>> future = new AtomicReference<>();
            context.getBean(TraceIdFilter.class).doFilter(request, response,
                    (req, res) -> future.set(worker.read()));

            Snapshot first = future.get().get(5, TimeUnit.SECONDS);
            assertThat(first.thread()).isNotSameAs(Thread.currentThread());
            assertThat(first.traceId()).isNotBlank().isEqualTo(response.getHeader(TRACE_ID_HEADER));
            assertThat(first.other()).isNull();
            Snapshot next = worker.read().get(5, TimeUnit.SECONDS);
            assertThat(next.thread()).isSameAs(first.thread());
            assertThat(next.traceId()).isNull();
        });
    }

    @Test
    void restoresWorkerStateWhenTheTaskFailsOrHasNoTraceId() {
        runner.withPropertyValues(ENABLED).run(context -> {
            TaskDecorator decorator = context.getBean(TaskDecorator.class);
            MDC.put(TRACE_ID, "submitted");
            Runnable failing = decorator.decorate(() -> {
                assertThat(MDC.get(TRACE_ID)).isEqualTo("submitted");
                throw new IllegalStateException("failed");
            });
            MDC.remove(TRACE_ID);
            Runnable absent = decorator.decorate(() -> assertThat(MDC.get(TRACE_ID)).isNull());

            MDC.put(TRACE_ID, "worker");
            MDC.put("other", "keep");
            assertThatThrownBy(failing::run).isInstanceOf(IllegalStateException.class).hasMessage("failed");
            assertThat(MDC.get(TRACE_ID)).isEqualTo("worker");
            absent.run();
            assertThat(MDC.get(TRACE_ID)).isEqualTo("worker");
            assertThat(MDC.get("other")).isEqualTo("keep");
        });
    }

    @Test
    void backsOffForAnApplicationDecorator() {
        TaskDecorator custom = task -> task;
        runner.withPropertyValues(ENABLED).withBean(TaskDecorator.class, () -> custom)
                .run(context -> assertThat(context).hasSingleBean(TaskDecorator.class)
                        .getBean(TaskDecorator.class).isSameAs(custom));
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableAsync
    static class AsyncTestConfig {
        @Bean
        Worker worker() {
            return new Worker();
        }
    }

    static class Worker {
        @Async
        public CompletableFuture<Snapshot> read() {
            return CompletableFuture.completedFuture(
                    new Snapshot(Thread.currentThread(), MDC.get(TRACE_ID), MDC.get("other")));
        }
    }

    record Snapshot(Thread thread, String traceId, String other) {
    }
}
