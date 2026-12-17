package com.a02.boot.framework.crypto.replay;

import com.a02.boot.framework.crypto.core.CryptoErrorCode;
import com.a02.boot.framework.crypto.core.CryptoException;

import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 有界、并发安全的内存防重放 Nonce 存储实现。
 *
 * <p>使用 {@link ConcurrentHashMap#compute} 保证同 nonce 并发校验与写入的原子性；
 * 达到容量上限时先惰性清理全部过期记录，若清理后仍满则 fail-closed 拒绝，既避免 OOM 又不提前淘汰未过期 nonce。</p>
 */
public class InMemoryReplayProtectionStore implements ReplayProtectionStore {

    private final ConcurrentHashMap<String, Instant> seenNonces = new ConcurrentHashMap<>();
    private final int maxCacheSize;
    private final Clock clock;

    public InMemoryReplayProtectionStore(int maxCacheSize) {
        this(maxCacheSize, Clock.systemUTC());
    }

    public InMemoryReplayProtectionStore(int maxCacheSize, Clock clock) {
        if (maxCacheSize <= 0) {
            throw new IllegalArgumentException("maxCacheSize must be positive, got: " + maxCacheSize);
        }
        if (clock == null) {
            throw new IllegalArgumentException("clock must not be null");
        }
        this.maxCacheSize = maxCacheSize;
        this.clock = clock;
    }

    @Override
    public boolean markIfAbsent(String nonce, Instant expiresAt) {
        if (nonce == null || nonce.isBlank()) {
            throw new IllegalArgumentException("nonce must not be blank");
        }
        if (expiresAt == null) {
            throw new IllegalArgumentException("expiresAt must not be null");
        }

        Instant now = clock.instant();
        if (seenNonces.size() >= maxCacheSize) {
            evictExpired(now);
        }

        AtomicBoolean accepted = new AtomicBoolean(false);
        AtomicBoolean capacityExceeded = new AtomicBoolean(false);
        seenNonces.compute(nonce, (key, existingExpiry) -> {
            if (existingExpiry != null && existingExpiry.isAfter(now)) {
                return existingExpiry;
            }
            if (existingExpiry == null && seenNonces.size() >= maxCacheSize) {
                capacityExceeded.set(true);
                return null;
            }
            accepted.set(true);
            return expiresAt;
        });

        if (capacityExceeded.get()) {
            throw new CryptoException(CryptoErrorCode.REPLAY_DETECTED,
                    "防重放 Nonce 缓存已达上限 (" + maxCacheSize + ")，拒绝新请求以保障安全边界");
        }
        return accepted.get();
    }

    /**
     * 清理已过期条目并返回当前缓存条数（供监控或测试使用）。
     */
    public int evictExpired() {
        return evictExpired(clock.instant());
    }

    private int evictExpired(Instant now) {
        seenNonces.entrySet().removeIf(entry -> !entry.getValue().isAfter(now));
        return seenNonces.size();
    }
}
