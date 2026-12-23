package com.a02.boot.framework.redis.utils;

import com.a02.boot.framework.core.utils.SpringUtils;
import com.a02.boot.framework.redis.config.RedisAutoConfiguration;
import com.a02.boot.framework.redis.config.properties.RedissonProperties;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.client.RedisException;
import org.redisson.config.Config;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 单独连接本地临时 Redis。用 -Dtest=RedisCounterWindowIT -Da02.test.redisPort=端口号 运行。
 */
@EnabledIfSystemProperty(named = "a02.test.redisPort", matches = "[0-9]+")
class RedisCounterWindowIT {

    private static RedissonClient client;
    private final String key = "a02:test:counter:" + UUID.randomUUID();

    @BeforeAll
    static void connect() {
        Config config = new Config();
        config.useSingleServer().setAddress("redis://127.0.0.1:" + Integer.getInteger("a02.test.redisPort"));
        new RedisAutoConfiguration().redissonCustomizer(new RedissonProperties()).customize(config);
        client = Redisson.create(config);
        var beans = new DefaultListableBeanFactory();
        beans.registerSingleton("redissonClient", client);
        new SpringUtils().postProcessBeanFactory(beans);
    }

    @AfterEach
    void cleanUp() {
        client.getAtomicLong(key).delete();
    }

    @AfterAll
    static void disconnect() {
        if (client != null) {
            client.shutdown();
        }
    }

    @Test
    void newCounterExpiresWithoutSlidingOnAnotherIncrement() {
        assertEquals(1, RedisUtils.incrAtomicValue(key, Duration.ofMinutes(1)));
        long initial = RedisUtils.getTimeToLive(key);
        assertTrue(initial > 0 && initial <= 60_000);
        assertEquals(2, RedisUtils.incrAtomicValue(key, Duration.ofHours(1)));
        long remaining = RedisUtils.getTimeToLive(key);
        assertTrue(remaining > 0 && remaining <= initial);
        assertEquals(2, RedisUtils.getAtomicValue(key));
    }

    @Test
    void nextWindowStartsAtOneAfterTheFirstExpires() throws InterruptedException {
        assertEquals(1, RedisUtils.incrAtomicValue(key, Duration.ofMillis(200)));
        long start = System.nanoTime();
        while (client.getAtomicLong(key).isExists() && System.nanoTime() - start < TimeUnit.SECONDS.toNanos(5)) {
            Thread.sleep(20);
        }
        assertFalse(client.getAtomicLong(key).isExists());
        assertEquals(1, RedisUtils.incrAtomicValue(key, Duration.ofMinutes(1)));
        assertTrue(RedisUtils.getTimeToLive(key) > 0);
    }

    @Test
    void existingZeroIsNotANewWindow() {
        RedisUtils.setAtomicValue(key, 0);
        assertEquals(1, RedisUtils.incrAtomicValue(key, Duration.ofMinutes(1)));
        assertEquals(-1, RedisUtils.getTimeToLive(key));
    }

    @Test
    void preservesLongPrecisionAndLeavesAnOverflowingValueAlone() {
        RedisUtils.setAtomicValue(key, Long.MAX_VALUE - 1);
        assertEquals(Long.MAX_VALUE, RedisUtils.incrAtomicValue(key, Duration.ofSeconds(1)));
        assertThrows(RedisException.class, () -> RedisUtils.incrAtomicValue(key, Duration.ofSeconds(1)));
        assertEquals(Long.MAX_VALUE, RedisUtils.getAtomicValue(key));
    }

    @Test
    void invalidWindowsDoNotCreateAKey() {
        for (Duration window : new Duration[]{Duration.ZERO, Duration.ofMillis(-1), Duration.ofNanos(999_999)}) {
            assertThrows(IllegalArgumentException.class, () -> RedisUtils.incrAtomicValue(key, window));
        }
        assertThrows(ArithmeticException.class, () -> RedisUtils.incrAtomicValue(key, Duration.ofSeconds(Long.MAX_VALUE)));
        assertFalse(client.getAtomicLong(key).isExists());
    }

    @Test
    void concurrentFirstWritesShareOneExpiringCounter() throws Exception {
        var pool = Executors.newFixedThreadPool(8);
        try {
            var pending = new ArrayList<Future<Long>>();
            for (int i = 0; i < 64; i++) {
                pending.add(pool.submit(() -> RedisUtils.incrAtomicValue(key, Duration.ofMinutes(1))));
            }
            var counts = new HashSet<Long>();
            for (var call : pending) {
                long value = call.get(10, TimeUnit.SECONDS);
                assertTrue(value >= 1 && value <= 64);
                assertTrue(counts.add(value));
            }
            assertEquals(64, RedisUtils.getAtomicValue(key));
            assertTrue(RedisUtils.getTimeToLive(key) > 0);
        } finally {
            pool.shutdownNow();
        }
    }
}
