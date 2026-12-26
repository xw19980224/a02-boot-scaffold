package com.a02.boot.framework.protection.idempotent;

import com.a02.boot.framework.core.exception.BizException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AsyncIdempotentTest {

    private static final String KEY = "import:42";
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final AtomicReference<String> owner = new AtomicReference<>();
    private final ImportService service = new ImportService();
    private ImportService proxy;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        // 仅模拟同一个键的 SET NX 和按原令牌删除，业务调用经过真实 Spring AOP 代理。
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(values.setIfAbsent(eq(KEY), anyString(), eq(60L), eq(TimeUnit.SECONDS)))
                .thenAnswer(call -> owner.compareAndSet(null, call.getArgument(1)));
        when(redis.execute(eq(IdempotentAspect.UNLOCK_SCRIPT), eq(List.of(KEY)), anyString()))
                .thenAnswer(call -> owner.compareAndSet(call.getArgument(2), null) ? 1L : 0L);
        var factory = new AspectJProxyFactory(service);
        factory.addAspect(new IdempotentAspect(redis, (point, annotation) -> KEY, new ObjectMapper(), () -> "u1"));
        proxy = factory.getProxy();
    }

    @Test
    void allowsRetryAfterFailureButNotWhilePendingOrAfterSuccess() {
        assertSame(service.result, proxy.submit());
        assertConflict();
        service.result.completeExceptionally(new IllegalStateException("import failed"));

        service.result = CompletableFuture.completedFuture("ok");
        assertSame(service.result, proxy.submit());
        assertConflict();
    }

    @Test
    void lateFailureCannotRemoveAnotherAttemptsLock() {
        proxy.submit();
        String firstOwner = owner.get();
        owner.set("next-attempt");
        service.result.completeExceptionally(new IllegalStateException());
        verify(redis).execute(IdempotentAspect.UNLOCK_SCRIPT, List.of(KEY), firstOwner);
        assertThat(owner.get()).isEqualTo("next-attempt");
        assertConflict();
    }

    @Test
    void preservesBusinessErrorWhenAlreadyFailedAndRedisIsUnavailable() {
        var cause = new IllegalStateException("import failed");
        service.result = CompletableFuture.failedFuture(cause);
        when(redis.execute(eq(IdempotentAspect.UNLOCK_SCRIPT), eq(List.of(KEY)), anyString()))
                .thenThrow(new IllegalStateException("redis unavailable"));
        assertSame(service.result, proxy.submit());
        verify(redis).execute(IdempotentAspect.UNLOCK_SCRIPT, List.of(KEY), owner.get());
        assertThatThrownBy(service.result::join).hasCause(cause);
    }

    @Test
    void keepsLockByDefault() {
        proxy.submitWithDefaults();
        service.result.completeExceptionally(new IllegalStateException());
        assertConflict();
    }

    @Test
    void cancellationDoesNotProveTheImportStopped() {
        proxy.submit();
        service.result.cancel(false);
        assertConflict();
    }

    @Test
    @SuppressWarnings("unchecked")
    void callbackRegistrationFailureDoesNotChangeTheResultOrReleaseTheLock() {
        service.result = mock(CompletableFuture.class);
        when(service.result.whenComplete(any()))
                .thenThrow(new UnsupportedOperationException());
        assertSame(service.result, proxy.submit());
        assertConflict();
    }

    @Test
    void wrappedCancellationOrTimeoutKeepsLock() {
        for (var cause : List.of(new CancellationException(), new TimeoutException())) {
            owner.set(null);
            service.result = CompletableFuture.failedFuture(new CompletionException(cause));
            proxy.submit();
            assertConflict();
        }
    }

    @Test
    void executionWrapperCannotTurnCancellationOrTimeoutIntoARetry() {
        // Future.get() 抛出的 ExecutionException 可能被异步适配器再次包装。
        for (var cause : List.of(new CancellationException(), new TimeoutException())) {
            owner.set(null);
            var failure = new CompletionException(new ExecutionException(new CompletionException(cause)));
            service.result = CompletableFuture.failedFuture(failure);
            assertSame(service.result, proxy.submit());
            assertConflict();
        }
    }

    @Test
    void executionWrapperStillAllowsRetryAfterBusinessFailure() {
        service.result = CompletableFuture.failedFuture(new ExecutionException(new IllegalArgumentException()));
        proxy.submit();
        service.result = CompletableFuture.completedFuture("ok");
        assertSame(service.result, proxy.submit());
    }

    @Test
    void keepsLockForMissingOrExcessivelyNestedCauses() {
        Throwable nested = new IllegalStateException();
        for (int i = 0; i < 32; i++) {
            nested = new CompletionException(nested);
        }
        for (var cause : List.of(new ExecutionException((Throwable) null), nested)) {
            owner.set(null);
            service.result = CompletableFuture.failedFuture(cause);
            proxy.submit();
            assertConflict();
        }
    }

    private void assertConflict() {
        assertThatThrownBy(proxy::submit).isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getCode()).isEqualTo(409));
    }

    static class ImportService {
        CompletableFuture<String> result = new CompletableFuture<>();

        @Idempotent(timeout = 60, releaseOnAsyncFailure = true)
        public CompletionStage<String> submit() {
            return result;
        }

        @Idempotent(timeout = 60)
        public CompletionStage<String> submitWithDefaults() {
            return result;
        }
    }
}
