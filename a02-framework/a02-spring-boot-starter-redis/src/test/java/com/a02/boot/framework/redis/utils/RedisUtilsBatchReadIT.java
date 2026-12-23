package com.a02.boot.framework.redis.utils;

import com.a02.boot.framework.core.utils.SpringUtils;
import com.a02.boot.framework.redis.config.RedisAutoConfiguration;
import com.a02.boot.framework.redis.config.properties.RedissonProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Use a dedicated local Redis. Add -Dredis.test.cluster=true for a cluster seed port. */
@EnabledIfSystemProperty(named = "redis.test.port", matches = "[0-9]+")
class RedisUtilsBatchReadIT {

    @Test
    void readsAPageWithTheStarterCodec() {
        Config config = new Config();
        String address = "redis://127.0.0.1:" + System.getProperty("redis.test.port");
        if (Boolean.getBoolean("redis.test.cluster")) {
            config.useClusterServers().addNodeAddress(address);
        } else {
            config.useSingleServer().setAddress(address);
        }
        new RedisAutoConfiguration().redissonCustomizer(new RedissonProperties()).customize(config);
        RedissonClient client = Redisson.create(config);
        try {
            var factory = new DefaultListableBeanFactory();
            factory.registerSingleton("redissonClient", client);
            new SpringUtils().postProcessBeanFactory(factory);

            String prefix = "a02:batch:" + UUID.randomUUID() + ":";
            // Tags 0, 1 and 3 place the keys in slots 13907, 9842 and 1584.
            String[] groups = {prefix + "{0}:", prefix + "{1}:", prefix + "{3}:"};
            Duration ttl = Duration.ofMinutes(1);
            Map<String, String> expected = new LinkedHashMap<>();
            for (int i = 0; i < 50; i++) {
                String key = groups[i % groups.length] + i;
                RedisUtils.setCacheObject(key, "product-" + i, ttl);
                expected.put(key, RedisUtils.getCacheObject(key));
                assertEquals("product-" + i, expected.get(key));
            }
            var list = client.getList(groups[0] + "list");
            list.add("other Redis type");
            list.expire(ttl);
            var keys = new ArrayList<>(expected.keySet());
            keys.add(groups[1] + "missing");
            keys.add(groups[0] + "list");
            keys.add(groups[0] + 0);
            var original = List.copyOf(keys);
            Map<String, String> actual = RedisUtils.getCacheObjects(keys);

            assertEquals(expected, actual);
            assertEquals(original, keys);
            assertTrue(RedisUtils.getCacheObjects(null).isEmpty());
            assertTrue(RedisUtils.getCacheObjects(List.of()).isEmpty());
            assertThrows(NullPointerException.class,
                    () -> RedisUtils.getCacheObjects(Arrays.asList(groups[0] + 0, null)));
        } finally {
            client.shutdown();
        }
    }
}
