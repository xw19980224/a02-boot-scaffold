package com.a02.boot.framework.redis.utils;

import com.a02.boot.framework.core.utils.SpringUtils;
import com.a02.boot.framework.redis.config.RedisAutoConfiguration;
import com.a02.boot.framework.redis.config.properties.RedissonProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.redisson.Redisson;
import org.redisson.config.Config;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 在独立测试进程中运行，显式指定本机测试 Redis 的端口。只读写本次生成的随机键。
 * 例如在项目根目录使用 {@code mvn -pl :a02-spring-boot-starter-redis -am
 * -Dtest=RedisListPollIT -Dsurefire.failIfNoSpecifiedTests=false -Da02.redis.test.port=6379 test}。
 */
@EnabledIfSystemProperty(named = "a02.redis.test.port", matches = "[0-9]+")
class RedisListPollIT {

    @Test
    void pollsExistingListsInDisjointFifoBatches() throws Exception {
        var config = new Config();
        config.useSingleServer().setAddress("redis://127.0.0.1:" + System.getProperty("a02.redis.test.port"));
        new RedisAutoConfiguration().redissonCustomizer(new RedissonProperties()).customize(config);
        var client = Redisson.create(config);
        String key = "a02:test:poll:" + UUID.randomUUID();
        var workers = Executors.newFixedThreadPool(2);
        try {
            var beans = new DefaultListableBeanFactory();
            beans.registerSingleton("redisson", client);
            new SpringUtils().postProcessBeanFactory(beans);

            assertTrue(RedisUtils.pollCacheList(key, 1).isEmpty());

            RedisUtils.setCacheList(key, List.of("甲", "甲", "乙"));
            assertTrue(RedisUtils.expire(key, Duration.ofMinutes(2)));
            assertEquals(List.of("甲", "甲"), RedisUtils.pollCacheList(key, 2));
            assertTrue(RedisUtils.getTimeToLive(key) > 0);
            assertEquals(List.of("乙"), RedisUtils.pollCacheList(key, 2));

            RedisUtils.setCacheList(key, List.of("甲", "乙", "丙", "丁", "戊"));
            RedisUtils.addCacheList(key, "己");
            assertThrows(IllegalArgumentException.class, () -> RedisUtils.pollCacheList(key, 0));
            assertThrows(IllegalArgumentException.class, () -> RedisUtils.pollCacheList(key, -1));
            assertEquals(List.of("甲", "乙"), RedisUtils.getCacheListRange(key, 0, 1));

            var start = new CyclicBarrier(2);
            Callable<List<String>> take = () -> {
                start.await(5, TimeUnit.SECONDS);
                return RedisUtils.pollCacheList(key, 2);
            };
            var a = workers.submit(take);
            var b = workers.submit(take);
            assertEquals(Set.of(List.of("甲", "乙"), List.of("丙", "丁")),
                    Set.of(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS)));
            assertEquals(List.of("戊", "己"), RedisUtils.pollCacheList(key, 3));
            assertTrue(RedisUtils.pollCacheList(key, 1).isEmpty());
        } finally {
            workers.shutdownNow();
            try {
                client.getList(key).delete();
            } finally {
                client.shutdown();
            }
        }
    }
}
