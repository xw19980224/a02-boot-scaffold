package com.a02.boot.framework.redis.utils;

import com.a02.boot.framework.core.utils.SpringUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.redisson.Redisson;
import org.redisson.client.RedisException;
import org.redisson.client.codec.StringCodec;
import org.redisson.config.Config;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 使用独立的本机 Redis 3.2+ 和单独的测试 JVM，避免共享 RedisUtils 的静态客户端。
 * 指定 -Dtest=RedisValueSizeIT -Da02.test.redis.port=端口 后运行。
 */
@EnabledIfSystemProperty(named = "a02.test.redis.port", matches = "[0-9]+")
class RedisValueSizeIT {

    @Test
    void measuresEncodedValuesWithoutReadingOrChangingThem() {
        Config config = new Config();
        config.setCodec(StringCodec.INSTANCE);
        config.useSingleServer().setAddress("redis://127.0.0.1:" + System.getProperty("a02.test.redis.port"));
        var client = Redisson.create(config);
        String key = "value-size:" + UUID.randomUUID();
        String hash = key + ":hash";
        try {
            var factory = new DefaultListableBeanFactory();
            factory.registerSingleton("redissonClient", client);
            new SpringUtils().postProcessBeanFactory(factory);

            assertEquals(0, RedisUtils.getCacheObjectSizeInBytes(key));
            assertEquals(0, RedisUtils.getCacheMapValueSizeInBytes(hash, "正文"));
            RedisUtils.setCacheObject(key, "");
            RedisUtils.setCacheMapValue(hash, "空", "");
            assertEquals(0, RedisUtils.getCacheObjectSizeInBytes(key));
            assertEquals(0, RedisUtils.getCacheMapValueSizeInBytes(hash, "空"));
            assertEquals(0, RedisUtils.getCacheMapValueSizeInBytes(hash, "正文"));

            RedisUtils.setCacheObject(key, "A中");
            RedisUtils.setCacheMapValue(hash, "正文", "x".repeat(1024 * 1024));
            assertEquals(4, RedisUtils.getCacheObjectSizeInBytes(key));
            assertEquals(1024 * 1024, RedisUtils.getCacheMapValueSizeInBytes(hash, "正文"));
            assertEquals(0, RedisUtils.getCacheMapValueSizeInBytes(hash, "空"));
            assertThrows(RedisException.class, () -> RedisUtils.getCacheObjectSizeInBytes(hash));
            assertThrows(RedisException.class, () -> RedisUtils.getCacheMapValueSizeInBytes(key, "正文"));
        } finally {
            try {
                client.getKeys().delete(key, hash);
            } finally {
                client.shutdown();
            }
        }
    }
}
