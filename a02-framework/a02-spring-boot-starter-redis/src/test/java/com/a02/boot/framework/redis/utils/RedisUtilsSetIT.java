package com.a02.boot.framework.redis.utils;

import com.a02.boot.framework.core.utils.SpringUtils;
import com.a02.boot.framework.redis.config.RedisAutoConfiguration;
import com.a02.boot.framework.redis.config.properties.RedissonProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.redisson.Redisson;
import org.redisson.api.RSet;
import org.redisson.config.Config;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** 指定本地临时 Redis 的端口，单独跑此类。RedisUtils 会缓存首次取到的客户端。 */
@EnabledIfSystemProperty(named = "a02.test.redis.port", matches = "[1-9][0-9]{0,4}")
class RedisUtilsSetIT {

    @Test
    void scansDecodedMembersAndStopsOnFirstMatch() {
        var config = new Config();
        new RedisAutoConfiguration().redissonCustomizer(new RedissonProperties()).customize(config);
        config.useSingleServer().setAddress("redis://127.0.0.1:" + System.getProperty("a02.test.redis.port"));
        var client = Redisson.create(config);
        try {
            var beans = new DefaultListableBeanFactory();
            beans.registerSingleton("redissonClient", client);
            new SpringUtils().postProcessBeanFactory(beans);
            assertSame(client, RedisUtils.getClient());

            String key = "test:set:" + UUID.randomUUID();
            assertFalse(RedisUtils.anyMatchCacheSet(key, 1, value -> fail("缺失键不应调用回调")));
            RSet<String> set = client.getSet(key);
            set.addAll(List.of("甲|5", "乙|11", "丙|8"));
            assertTrue(set.expire(Duration.ofMinutes(1)));

            assertTrue(RedisUtils.<String>anyMatchCacheSet(key, 1, s -> s.endsWith("|11")));
            assertFalse(RedisUtils.<String>anyMatchCacheSet(key, 1, s -> s.startsWith("丁")));
            var calls = new AtomicInteger();
            assertTrue(RedisUtils.anyMatchCacheSet(key, 1, s -> {
                calls.incrementAndGet();
                return true;
            }));
            assertEquals(1, calls.get());
            assertThrows(IllegalArgumentException.class, () -> RedisUtils.anyMatchCacheSet(key, 0, s -> true));
            var error = new IllegalStateException("test");
            assertSame(error, assertThrows(IllegalStateException.class,
                    () -> RedisUtils.anyMatchCacheSet(key, 1, s -> { throw error; })));
            assertEquals(3, set.size());
            assertTrue(set.remainTimeToLive() > 0);
        } finally {
            client.shutdown();
        }
    }
}
