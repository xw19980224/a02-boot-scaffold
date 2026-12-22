package com.a02.boot.framework.redis.config;

import com.a02.boot.framework.redis.config.properties.RedissonProperties;
import org.junit.jupiter.api.Test;
import org.redisson.config.Config;
import org.redisson.config.ConfigSupport;
import org.redisson.config.ReadMode;
import org.redisson.config.SubscriptionMode;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 *
 */
public class RedisAutoConfigurationTest {

    private static final Map<String, String> BOTH_MODES = Map.of(
            "redisson.single-server-config.timeout", "2300",
            "redisson.cluster-servers-config.timeout", "4600");

    private void apply(Config config, Map<String, String> settings) {
        var binder = new Binder(new MapConfigurationPropertySource(settings));
        var properties = binder.bind("redisson", RedissonProperties.class).get();
        new RedisAutoConfiguration().redissonCustomizer(properties).customize(config);
    }

    @Test
    void singleServerIgnoresClusterSettings() {
        var config = new Config();
        var single = config.useSingleServer().setAddress("redis://localhost:6379");

        apply(config, BOTH_MODES);

        assertSame(single, ConfigSupport.getConfig(config));
        assertEquals(2300, single.getTimeout());
        assertEquals("redis://localhost:6379", single.getAddress());
    }

    @Test
    void clusterIgnoresSingleServerSettings() {
        var config = new Config();
        var cluster = config.useClusterServers().addNodeAddress("redis://localhost:7000");

        apply(config, BOTH_MODES);

        assertSame(cluster, ConfigSupport.getConfig(config));
        assertEquals(4600, cluster.getTimeout());
        assertTrue(cluster.getNodeAddresses().contains("redis://localhost:7000"));
    }

    @Test
    void sentinelKeepsItsOwnSettings() {
        var config = new Config();
        var sentinel = config.useSentinelServers().setMasterName("orders").setTimeout(3200);

        apply(config, BOTH_MODES);

        assertSame(sentinel, ConfigSupport.getConfig(config));
        assertEquals(3200, sentinel.getTimeout());
        assertEquals("orders", sentinel.getMasterName());
    }

    @Test
    void masterSlaveKeepsNativeAddressesAndTimeout() {
        var config = new Config();
        var servers = config.useMasterSlaveServers()
                .setMasterAddress("redis://localhost:6379")
                .addSlaveAddress("redis://localhost:6380")
                .setTimeout(3100);

        apply(config, BOTH_MODES);

        assertSame(servers, ConfigSupport.getConfig(config));
        assertEquals("redis://localhost:6379", servers.getMasterAddress());
        assertTrue(servers.getSlaveAddresses().contains("redis://localhost:6380"));
        assertEquals(3100, servers.getTimeout());
    }

    @Test
    void replicatedKeepsNativeNodesAndTimeoutWithClusterDefaults() {
        var config = new Config();
        var servers = config.useReplicatedServers()
                .addNodeAddress("redis://localhost:6379", "redis://localhost:6380")
                .setTimeout(3200);

        apply(config, Map.of("redisson.cluster-servers-config.timeout", "4600"));

        assertSame(servers, ConfigSupport.getConfig(config));
        assertEquals(List.of("redis://localhost:6379", "redis://localhost:6380"),
                servers.getNodeAddresses());
        assertEquals(3200, servers.getTimeout());
    }

    @Test
    void emptyConfigStillInitializesTheRequestedMode() {
        var single = new Config();
        apply(single, Map.of("redisson.single-server-config.timeout", "2300"));
        assertTrue(single.isSingleConfig());
        assertEquals(2300, ConfigSupport.getConfig(single).getTimeout());

        var cluster = new Config();
        apply(cluster, Map.of("redisson.cluster-servers-config.timeout", "4600"));
        assertTrue(cluster.isClusterConfig());
        assertEquals(4600, ConfigSupport.getConfig(cluster).getTimeout());
    }

    @Test
    void nativePoolValidationStillRunsAfterCustomization() {
        var config = new Config();
        config.useMasterSlaveServers().setMasterConnectionMinimumIdleSize(8).setMasterConnectionPoolSize(4);

        apply(config, BOTH_MODES);

        assertThrows(IllegalArgumentException.class, () -> ConfigSupport.getConfig(config));
    }

    @Test
    void singleMinimumIdleAloneLeavesAValidPool() {
        var config = new Config();
        var server = config.useSingleServer();
        int poolSize = server.getConnectionPoolSize();

        apply(config, Map.of("redisson.single-server-config.connection-minimum-idle-size", "1"));

        assertEquals(1, server.getConnectionMinimumIdleSize());
        assertSame(server, ConfigSupport.getConfig(config));
        assertEquals(poolSize, server.getConnectionPoolSize());
    }

    @Test
    void singleTimeoutPreservesExistingSettings() {
        var config = new Config();
        var server = config.useSingleServer().setClientName("orders")
                .setConnectionPoolSize(48).setConnectionMinimumIdleSize(4)
                .setIdleConnectionTimeout(9000).setSubscriptionConnectionPoolSize(32);

        apply(config, Map.of("redisson.single-server-config.timeout", "2300"));

        assertEquals(2300, server.getTimeout());
        assertEquals("orders", server.getClientName());
        assertEquals(48, server.getConnectionPoolSize());
        assertEquals(4, server.getConnectionMinimumIdleSize());
        assertEquals(9000, server.getIdleConnectionTimeout());
        assertEquals(32, server.getSubscriptionConnectionPoolSize());
    }

    @Test
    void clusterNamePreservesPoolSizesAndModes() {
        var config = new Config();
        var cluster = config.useClusterServers().setMasterConnectionPoolSize(41)
                .setSlaveConnectionPoolSize(42).setSubscriptionConnectionPoolSize(43)
                .setMasterConnectionMinimumIdleSize(5).setSlaveConnectionMinimumIdleSize(6)
                .setReadMode(ReadMode.MASTER_SLAVE).setSubscriptionMode(SubscriptionMode.SLAVE)
                .setTimeout(4200).setIdleConnectionTimeout(8300);

        apply(config, Map.of("redisson.cluster-servers-config.client-name", "reports"));

        assertEquals("reports", cluster.getClientName());
        assertEquals(41, cluster.getMasterConnectionPoolSize());
        assertEquals(42, cluster.getSlaveConnectionPoolSize());
        assertEquals(43, cluster.getSubscriptionConnectionPoolSize());
        assertEquals(5, cluster.getMasterConnectionMinimumIdleSize());
        assertEquals(6, cluster.getSlaveConnectionMinimumIdleSize());
        assertEquals(ReadMode.MASTER_SLAVE, cluster.getReadMode());
        assertEquals(SubscriptionMode.SLAVE, cluster.getSubscriptionMode());
        assertEquals(4200, cluster.getTimeout());
        assertEquals(8300, cluster.getIdleConnectionTimeout());
    }

    @Test
    void explicitZeroAndModesAreApplied() {
        var config = new Config();
        var cluster = config.useClusterServers().setMasterConnectionMinimumIdleSize(7)
                .setReadMode(ReadMode.SLAVE).setSubscriptionMode(SubscriptionMode.SLAVE);

        apply(config, Map.of(
                "redisson.cluster-servers-config.master-connection-minimum-idle-size", "0",
                "redisson.cluster-servers-config.read-mode", "MASTER",
                "redisson.cluster-servers-config.subscription-mode", "MASTER"));

        assertEquals(0, cluster.getMasterConnectionMinimumIdleSize());
        assertEquals(ReadMode.MASTER, cluster.getReadMode());
        assertEquals(SubscriptionMode.MASTER, cluster.getSubscriptionMode());
    }

    @Test
    void invalidExplicitPoolSizeStillFailsValidation() {
        var config = new Config();
        apply(config, Map.of(
                "redisson.single-server-config.connection-minimum-idle-size", "8",
                "redisson.single-server-config.connection-pool-size", "4"));

        assertThrows(IllegalArgumentException.class, () -> ConfigSupport.getConfig(config));
    }
}
