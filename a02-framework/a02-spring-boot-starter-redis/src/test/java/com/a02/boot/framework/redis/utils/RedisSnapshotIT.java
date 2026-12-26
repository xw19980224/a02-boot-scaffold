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

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 使用独立的本地 Redis 7+，在单独的测试进程中运行
 * {@code -Dtest=RedisSnapshotIT -Da02.snapshot.port=端口}。
 */
@EnabledIfSystemProperty(named = "a02.snapshot.port", matches = "[0-9]+")
class RedisSnapshotIT {

    @Test
    void replacesContentAndExpiryOnlyWhenSnapshotExists() {
        Config config = new Config();
        config.useSingleServer().setAddress("redis://127.0.0.1:" + System.getProperty("a02.snapshot.port"));
        new RedisAutoConfiguration().redissonCustomizer(new RedissonProperties()).customize(config);
        var client = Redisson.create(config);
        try {
            var beans = new DefaultListableBeanFactory();
            beans.registerSingleton("redisson", client);
            new SpringUtils().postProcessBeanFactory(beans);
            String prefix = "{" + UUID.randomUUID() + "}";
            String live = prefix + ":live";
            String stage = prefix + ":stage";
            try {
                var oldData = Map.of("a", "1", "b", "2");
                var newData = Map.of("a", "3");
                RedisUtils.setCacheMap(live, oldData);
                RedisUtils.setCacheMap(stage, newData);
                assertTrue(RedisUtils.expire(stage, 120));
                long expiry = client.getBucket(stage).getExpireTime();
                assertTrue(expiry > 0);
                assertEquals(oldData, RedisUtils.getCacheMap(live));

                RedisUtils.publishCacheSnapshot(stage, live);
                assertFalse(RedisUtils.isExistsObject(stage));
                assertEquals(newData, RedisUtils.getCacheMap(live));
                assertEquals(expiry, client.getBucket(live).getExpireTime());

                assertThrows(RedisException.class, () -> RedisUtils.publishCacheSnapshot(stage, live));
                assertThrows(IllegalArgumentException.class, () -> RedisUtils.publishCacheSnapshot(live, live));
                assertThrows(IllegalArgumentException.class, () -> RedisUtils.publishCacheSnapshot(" ", live));
                assertEquals(newData, RedisUtils.getCacheMap(live));
                assertEquals(expiry, client.getBucket(live).getExpireTime());
            } finally {
                client.getKeys().delete(stage, live);
            }
        } finally {
            client.shutdown();
        }
    }
}
