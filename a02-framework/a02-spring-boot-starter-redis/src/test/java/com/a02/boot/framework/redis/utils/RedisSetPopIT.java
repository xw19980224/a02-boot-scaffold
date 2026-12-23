package com.a02.boot.framework.redis.utils;

import com.a02.boot.framework.core.utils.SpringUtils;
import com.a02.boot.framework.redis.config.RedisAutoConfiguration;
import com.a02.boot.framework.redis.config.properties.RedissonProperties;
import org.junit.jupiter.api.Test;
import org.redisson.Redisson;
import org.redisson.config.Config;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

import java.time.Duration;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * RedisUtils 在类初始化时绑定客户端。用独立 JVM 对本机测试 Redis 单独运行：
 * <pre>
 * mvn -pl :a02-spring-boot-starter-redis -am -Dtest=RedisSetPopIT \
 *     -Dsurefire.failIfNoSpecifiedTests=false -Da02.redis.test.port=16379 test
 * </pre>
 */
class RedisSetPopIT {

    @Test
    void eachMemberIsReturnedOnceAndRemainingMembersKeepTheirExpiry() throws Exception {
        Integer port = Integer.getInteger("a02.redis.test.port");
        assertNotNull(port, "请指定本机测试 Redis 的端口 -Da02.redis.test.port");
        Config config = new Config();
        new RedisAutoConfiguration().redissonCustomizer(new RedissonProperties()).customize(config);
        config.useSingleServer().setAddress("redis://127.0.0.1:" + port);
        var client = Redisson.create(config);
        var pool = Executors.newFixedThreadPool(8);
        String key = "a02:test:pop:" + UUID.randomUUID();
        try {
            var factory = new DefaultListableBeanFactory();
            factory.registerSingleton("redissonClient", client);
            new SpringUtils().postProcessBeanFactory(factory);

            assertNull(RedisUtils.popRandomCacheSetValue(key));
            Set<String> input = IntStream.rangeClosed(0, 128)
                    .mapToObj(i -> "样本-" + i).collect(Collectors.toSet());
            RedisUtils.setCacheSet(key, input);
            RedisUtils.expire(key, Duration.ofMinutes(2));
            long ttl = RedisUtils.getTimeToLive(key);

            Set<String> claimed = new HashSet<>();
            claimed.add(RedisUtils.popRandomCacheSetValue(key));
            long remaining = RedisUtils.getTimeToLive(key);
            assertTrue(remaining > 0 && remaining <= ttl);

            Callable<String> pop = () -> RedisUtils.popRandomCacheSetValue(key);
            var tasks = Collections.nCopies(input.size() - 1, pop);
            for (var result : pool.invokeAll(tasks, 30, TimeUnit.SECONDS)) {
                assertTrue(claimed.add(result.get()), "同一成员被取出多次");
            }
            assertEquals(input, claimed);
            assertFalse(RedisUtils.isExistsObject(key));
            assertNull(RedisUtils.popRandomCacheSetValue(key));
        } finally {
            pool.shutdownNow();
            try {
                client.getKeys().delete(key);
            } finally {
                client.shutdown();
            }
        }
    }
}
