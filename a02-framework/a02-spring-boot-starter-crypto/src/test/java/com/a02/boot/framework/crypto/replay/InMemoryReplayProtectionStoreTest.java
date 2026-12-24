package com.a02.boot.framework.crypto.replay;

import com.a02.boot.framework.crypto.core.CryptoErrorCode;
import com.a02.boot.framework.crypto.core.CryptoException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class InMemoryReplayProtectionStoreTest {

    @Test
    void rejectsReplayWithinWindowAndAcceptsAfterExpiry() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-18T00:00:00Z"));
        InMemoryReplayProtectionStore store = new InMemoryReplayProtectionStore(100, clock);

        Instant expiry = clock.instant().plus(Duration.ofMinutes(5));
        assertTrue(store.markIfAbsent("nonce-1", expiry));
        assertFalse(store.markIfAbsent("nonce-1", expiry));

        clock.advance(Duration.ofMinutes(5));
        assertTrue(store.markIfAbsent("nonce-1", clock.instant().plus(Duration.ofMinutes(5))));
    }

    @Test
    void enforcesBoundedCapacityAndFailsClosedWhenFullOfLiveNonces() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-18T00:00:00Z"));
        InMemoryReplayProtectionStore store = new InMemoryReplayProtectionStore(2, clock);

        Instant expiry = clock.instant().plus(Duration.ofMinutes(1));
        assertTrue(store.markIfAbsent("n1", expiry));
        assertTrue(store.markIfAbsent("n2", expiry));

        CryptoException overflow = assertThrows(CryptoException.class,
                () -> store.markIfAbsent("n3", expiry));
        assertEquals(CryptoErrorCode.REPLAY_DETECTED, overflow.getErrorCode());

        // 过期后自动清理并允许写入新 nonce
        clock.advance(Duration.ofMinutes(2));
        assertTrue(store.markIfAbsent("n3", clock.instant().plus(Duration.ofMinutes(1))));
    }

    @Test
    void onlyOneConcurrentCallerWinsSameNonce() throws Exception {
        InMemoryReplayProtectionStore store = new InMemoryReplayProtectionStore(100);
        int threads = 16;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Boolean>> futures = new ArrayList<>();

        try {
            Instant expiry = Instant.now().plus(Duration.ofMinutes(5));
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    return store.markIfAbsent("same-nonce", expiry);
                }));
            }
            ready.await();
            go.countDown();

            long winners = 0;
            for (Future<Boolean> future : futures) {
                if (future.get()) {
                    winners++;
                }
            }
            assertEquals(1L, winners);
        } finally {
            pool.shutdownNow();
        }
    }

    private static final class MutableClock extends Clock {
        private final AtomicReference<Instant> current;

        private MutableClock(Instant initial) {
            this.current = new AtomicReference<>(initial);
        }

        void advance(Duration duration) {
            current.updateAndGet(instant -> instant.plus(duration));
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current.get();
        }
    }
}
