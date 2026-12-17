package com.a02.boot.framework.redis.utils;

import com.a02.boot.framework.core.utils.SpringUtils;
import com.a02.boot.framework.redis.config.RedisAutoConfiguration;
import com.a02.boot.framework.redis.config.properties.RedissonProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.redisson.Redisson;
import org.redisson.client.RedisException;
import org.redisson.config.Config;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

import java.time.Duration;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * RedisUtils 在类初始化时获取客户端。请单独运行本测试，指定本机测试 Redis 的端口：
 * <pre>
 * mvn -pl :a02-spring-boot-starter-redis -am -Dtest=RedisSetMembershipIT \
 *     -Dsurefire.failIfNoSpecifiedTests=false -Da02.redis.test.port=16379 test
 * </pre>
 */
@EnabledIfSystemProperty(named = "a02.redis.test.port", matches = "[0-9]+")
class RedisSetMembershipIT {

    @Test
    void checksOneMemberWithoutChangingTheSetOrItsExpiry() {
        Config config = new Config();
        new RedisAutoConfiguration().redissonCustomizer(new RedissonProperties()).customize(config);
        config.useSingleServer().setAddress("redis://127.0.0.1:" + System.getProperty("a02.redis.test.port"));
        var client = Redisson.create(config);
        String key = "a02:test:set:" + UUID.randomUUID();
        try {
            var factory = new DefaultListableBeanFactory();
            factory.registerSingleton("redissonClient", client);
            new SpringUtils().postProcessBeanFactory(factory);

            assertFalse(RedisUtils.containsCacheSetValue(key, "会员"));
            assertFalse(RedisUtils.isExistsObject(key));
            RedisUtils.setCacheSet(key, Set.of("会员", "42"));
            RedisUtils.expire(key, Duration.ofMinutes(1));
            long ttl = RedisUtils.getTimeToLive(key);

            assertTrue(RedisUtils.containsCacheSetValue(key, "会员"));
            assertTrue(RedisUtils.containsCacheSetValue(key, "42"));
            assertFalse(RedisUtils.containsCacheSetValue(key, 42));
            assertFalse(RedisUtils.containsCacheSetValue(key, "访客"));
            assertEquals(Set.of("会员", "42"), RedisUtils.getCacheSet(key));
            long remaining = RedisUtils.getTimeToLive(key);
            assertTrue(remaining > 0 && remaining <= ttl);

            // 内容相同的两个数组在 Java 中引用不同，按写入的字节查询仍应命中。
            RedisUtils.addCacheSet(key, new byte[]{1, 2});
            assertTrue(RedisUtils.containsCacheSetValue(key, new byte[]{1, 2}));

            RedisUtils.setCacheObject(key, "会员");
            assertThrows(RedisException.class, () -> RedisUtils.containsCacheSetValue(key, "会员"));
        } finally {
            try {
                client.getKeys().delete(key);
            } finally {
                client.shutdown();
            }
        }
    }
}
