package com.a02.boot.framework.web.log.aspect;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.a02.boot.framework.common.constants.CommonConstants;
import com.a02.boot.framework.common.domain.ApiResponse;
import com.a02.boot.framework.web.log.annotation.WebLog;
import com.a02.boot.framework.web.log.entity.ApiLog;
import com.a02.boot.framework.web.log.event.WebLogEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class AsyncWebLogTest {
    private final List<ApiLog> events = new ArrayList<>();
    private final Endpoint target = new Endpoint();
    private final Endpoint proxy;
    private String publishingTrace;
    private boolean failListener;

    AsyncWebLogTest() {
        AspectJProxyFactory factory = new AspectJProxyFactory(target);
        factory.addAspect(new LogAspect(new ObjectMapper(), event -> {
            publishingTrace = MDC.get(CommonConstants.TRACE_ID);
            events.add(((WebLogEvent) event).getApiLog());
            if (failListener) {
                throw new IllegalStateException("listener failed");
            }
        }));
        proxy = factory.getProxy();
    }

    @AfterEach
    void clearTrace() {
        MDC.remove(CommonConstants.TRACE_ID);
    }

    private ApiLog onlyEvent() {
        assertEquals(1, events.size());
        return events.get(0);
    }

    @Test
    void waitsForResultAndRestoresWorkerTrace() throws Exception {
        MDC.put(CommonConstants.TRACE_ID, "request");
        assertSame(target.pending, proxy.call());
        assertTrue(events.isEmpty());
        String restored = CompletableFuture.supplyAsync(() -> {
            MDC.put(CommonConstants.TRACE_ID, "worker");
            try {
                target.pending.complete(Map.of("token", "hidden", "id", 42));
                return MDC.get(CommonConstants.TRACE_ID);
            } finally {
                MDC.remove(CommonConstants.TRACE_ID);
            }
        }).get(5, TimeUnit.SECONDS);
        assertEquals("worker", restored);
        assertEquals("request", publishingTrace);
        ApiLog log = onlyEvent();
        assertEquals("request", log.getTraceId());
        assertEquals(0, log.getStatus());
        assertTrue(log.getResponse().contains("42"));
        assertFalse(log.getResponse().contains("hidden"));
        assertEquals(log.getEndTime() - log.getStartTime(), log.getCostTime());
    }

    @Test
    void recognizesAlreadyCompletedBusinessFailure() {
        target.pending.complete(ApiResponse.failed(503, "unavailable"));
        assertSame(target.pending, proxy.call());
        assertEquals("ApiResponse code=503", onlyEvent().getErrorMsg());
        assertEquals(1, onlyEvent().getStatus());
        assertNull(MDC.get(CommonConstants.TRACE_ID));
    }

    @Test
    void preservesOriginalFailure() {
        IllegalStateException cause = new IllegalStateException("job failed");
        CompletionStage<Object> returned = proxy.call();
        target.pending.completeExceptionally(cause);
        assertSame(cause, assertThrows(CompletionException.class,
                () -> returned.toCompletableFuture().join()).getCause());
        assertEquals(1, onlyEvent().getStatus());
        assertTrue(onlyEvent().getErrorMsg().contains("job failed"));
    }

    @Test
    void unwrapsCompletionExceptionOnlyForLogging() {
        CompletionException wrapper = new CompletionException(new IllegalArgumentException("invalid"));
        proxy.call();
        target.pending.completeExceptionally(wrapper);
        assertSame(wrapper, assertThrows(CompletionException.class, target.pending::join));
        assertEquals(1, onlyEvent().getStatus());
        assertTrue(onlyEvent().getErrorMsg().startsWith("IllegalArgumentException"));
    }

    @Test
    void listenerFailureIsLoggedAndDoesNotChangeResult() {
        Logger logger = (Logger) LoggerFactory.getLogger(LogAspect.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            failListener = true;
            MDC.put(CommonConstants.TRACE_ID, "origin");
            CompletionStage<Object> returned = proxy.call();
            assertTrue(events.isEmpty());
            MDC.put(CommonConstants.TRACE_ID, "completion");
            target.pending.complete("ok");
            assertEquals("ok", returned.toCompletableFuture().join());
            assertEquals("completion", MDC.get(CommonConstants.TRACE_ID));
            assertEquals("origin", publishingTrace);
            assertEquals(0, onlyEvent().getStatus());
            assertTrue(appender.list.stream().anyMatch(event -> event.getThrowableProxy() != null
                    && "listener failed".equals(event.getThrowableProxy().getMessage())));
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }

    @Test
    void interleavedRequestsKeepSeparateResultsAndTraces() {
        MDC.put(CommonConstants.TRACE_ID, "first");
        CompletableFuture<Object> first = target.pending;
        proxy.call();
        MDC.put(CommonConstants.TRACE_ID, "second");
        target.pending = new CompletableFuture<>();
        proxy.call();
        MDC.remove(CommonConstants.TRACE_ID);
        target.pending.complete(ApiResponse.failed(500, "failed"));
        first.complete(null);
        assertEquals(2, events.size());
        assertEquals("second", events.get(0).getTraceId());
        assertEquals(1, events.get(0).getStatus());
        assertEquals("first", events.get(1).getTraceId());
        assertEquals(0, events.get(1).getStatus());
        assertEquals("", events.get(1).getResponse());
        assertNull(MDC.get(CommonConstants.TRACE_ID));
    }

    @Test
    void cancellationIsFailure() {
        proxy.call();
        target.pending.cancel(false);
        assertTrue(target.pending.isCancelled());
        assertEquals(1, onlyEvent().getStatus());
    }

    @Test
    void respectsDisabledResponseLogging() {
        proxy.noBody();
        target.pending.complete(ApiResponse.failed(400, "private"));
        assertEquals("", onlyEvent().getResponse());
        assertEquals(1, onlyEvent().getStatus());
    }

    @Test
    void synchronousResultIsStillImmediate() {
        assertEquals("done", proxy.sync());
        assertEquals(0, onlyEvent().getStatus());
        assertTrue(onlyEvent().getResponse().contains("done"));
    }

    @Test
    void synchronousExceptionIsStillPropagated() {
        assertThrows(IllegalArgumentException.class, proxy::fail);
        assertEquals(1, onlyEvent().getStatus());
    }

    static class Endpoint {
        CompletableFuture<Object> pending = new CompletableFuture<>();

        @WebLog
        public CompletionStage<Object> call() {
            return pending;
        }

        @WebLog(isSaveResponseData = false)
        public CompletableFuture<Object> noBody() {
            return pending;
        }

        @WebLog
        public String sync() {
            return "done";
        }

        @WebLog
        public void fail() {
            throw new IllegalArgumentException("bad input");
        }
    }
}
