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
import org.redisson.api.RMap;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 使用本机临时 Redis 单独运行本类，避免 RedisUtils 缓存的客户端影响其他测试。
 * 指定 -Dtest=RedisMapKeySetIT -Da02.test.redisPort=端口号。
 */
@EnabledIfSystemProperty(named = "a02.test.redisPort", matches = "[0-9]+")
class RedisMapKeySetIT {

    private static RedissonClient client;
    private final String key = "a02:test:fields:" + UUID.randomUUID();
    private final RMap<String, String> map = client.getMap(key);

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
        map.delete();
    }

    @AfterAll
    static void disconnect() {
        if (client != null) {
            client.shutdown();
        }
    }

    @Test
    void filteringOrClearingTheResultKeepsFieldValuesInRedis() {
        Map<String, String> original = Map.of("name", "demo", "city", "苏州", "颜色", "蓝");
        map.putAll(original);

        Set<String> fields = RedisUtils.getCacheMapKeySet(key);
        assertEquals(original.keySet(), fields);
        fields.retainAll(Set.of("name"));
        assertEquals(Set.of("name"), fields);
        assertEquals(original, map.readAllMap());

        fields.clear();
        assertTrue(fields.isEmpty());
        assertEquals(original, map.readAllMap());
    }

    @Test
    void snapshotsRemainStableAcrossWrites() {
        Set<String> empty = RedisUtils.getCacheMapKeySet(key);
        map.put("name", "demo");
        Set<String> first = RedisUtils.getCacheMapKeySet(key);
        map.put("city", "苏州");

        assertTrue(empty.isEmpty());
        assertEquals(Set.of("name"), first);
        assertEquals(Set.of("name", "city"), RedisUtils.getCacheMapKeySet(key));
    }
}
