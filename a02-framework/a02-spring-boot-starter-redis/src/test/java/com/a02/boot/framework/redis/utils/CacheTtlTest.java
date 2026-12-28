package com.a02.boot.framework.redis.utils;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class CacheTtlTest {

    @Test
    void distinguishesMissingFromPersistent() {
        CacheTtl missing = new CacheTtl(-2);
        CacheTtl persistent = new CacheTtl(-1);
        assertEquals(CacheTtl.State.MISSING, missing.state());
        assertEquals(CacheTtl.State.PERSISTENT, persistent.state());
        assertTrue(missing.remaining().isEmpty());
        assertTrue(persistent.remaining().isEmpty());
    }

    @Test
    void zeroStillHasAnExpiry() {
        CacheTtl ttl = new CacheTtl(0);
        assertEquals(CacheTtl.State.EXPIRING, ttl.state());
        assertEquals(Duration.ZERO, ttl.remaining().orElseThrow());
    }

    @Test
    void keepsMillisecondsWithoutRoundingOrOverflow() {
        for (long ms : new long[]{1, 1501, Long.MAX_VALUE}) {
            CacheTtl ttl = new CacheTtl(ms);
            assertEquals(CacheTtl.State.EXPIRING, ttl.state());
            assertEquals(Duration.ofMillis(ms), ttl.remaining().orElseThrow());
        }
    }

    @Test
    void rejectsUnknownSentinel() {
        assertThrows(IllegalArgumentException.class, () -> new CacheTtl(-3));
    }
}
