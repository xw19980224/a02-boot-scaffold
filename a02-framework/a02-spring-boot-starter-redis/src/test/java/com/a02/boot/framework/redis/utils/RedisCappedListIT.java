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
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 连接临时 Redis。单独运行时指定 -Da02.test.redisPort=端口号 和 -DreuseForks=false。 */
@EnabledIfSystemProperty(named = "a02.test.redisPort", matches = "[0-9]+")
class RedisCappedListIT {

    private static RedissonClient client;
    private final String key = "a02:test:recent:" + UUID.randomUUID();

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
        client.getKeys().delete(key);
    }

    @AfterAll
    static void disconnect() {
        if (client != null) {
            client.shutdown();
        }
    }

    @Test
    void keepsOnlyLatestIncludingDuplicates() {
        for (String value : List.of("甲", "乙", "丙", "乙")) {
            RedisUtils.appendAndTrimCacheList(key, value, 3);
        }
        assertEquals(List.of("乙", "丙", "乙"), RedisUtils.getCacheList(key));
        assertEquals(-1, RedisUtils.getTimeToLive(key));
        RedisUtils.addCacheList(key, "丁");
        assertEquals(List.of("乙", "丙", "乙", "丁"), RedisUtils.getCacheList(key));
    }

    @Test
    void shrinksOversizedListWithoutRenewingExpiry() {
        RedisUtils.setCacheList(key, List.of(1, 2, 3, 4));
        assertTrue(RedisUtils.expire(key, Duration.ofMinutes(1)));
        long before = RedisUtils.getTimeToLive(key);
        RedisUtils.appendAndTrimCacheList(key, 5, 2);
        assertEquals(List.of(4, 5), RedisUtils.getCacheList(key));
        long remaining = RedisUtils.getTimeToLive(key);
        assertTrue(remaining > 0 && remaining <= before);
    }

    @Test
    void keepsOneItemAndSupportsLargestLimit() {
        RedisUtils.addCacheList(key, "old");
        RedisUtils.appendAndTrimCacheList(key, "new", 1);
        assertEquals(List.of("new"), RedisUtils.getCacheList(key));
        RedisUtils.appendAndTrimCacheList(key, "next", Integer.MAX_VALUE);
        assertEquals(List.of("new", "next"), RedisUtils.getCacheList(key));
    }

    @Test
    void rejectsInvalidArgumentsBeforeWriting() {
        RedisUtils.addCacheList(key, "old");
        for (int limit : List.of(0, -1, Integer.MIN_VALUE)) {
            assertThrows(IllegalArgumentException.class, () -> RedisUtils.appendAndTrimCacheList(key, "new", limit));
        }
        assertThrows(IllegalArgumentException.class, () -> RedisUtils.appendAndTrimCacheList(key, null, 1));
        assertEquals(List.of("old"), RedisUtils.getCacheList(key));
    }

    @Test
    void reportsWrongTypeWithoutReplacingValue() {
        RedisUtils.setCacheObject(key, "old");
        assertThrows(RedisException.class, () -> RedisUtils.appendAndTrimCacheList(key, "new", 1));
        assertEquals("old", RedisUtils.getCacheObject(key));
    }

    @Test
    void concurrentWritersSeeAtMostTheLimit() throws Exception {
        var pool = Executors.newFixedThreadPool(8);
        try {
            var pending = new ArrayList<Future<Integer>>();
            for (int i = 0; i < 64; i++) {
                int value = i;
                pending.add(pool.submit(() -> {
                    RedisUtils.appendAndTrimCacheList(key, value, 8);
                    return client.getList(key).size();
                }));
            }
            for (var call : pending) {
                int size = call.get(10, TimeUnit.SECONDS);
                assertTrue(size > 0 && size <= 8);
            }
            List<Integer> recent = RedisUtils.getCacheList(key);
            assertEquals(8, recent.size());
            assertEquals(8, new HashSet<>(recent).size());
        } finally {
            pool.shutdownNow();
        }
    }
}
