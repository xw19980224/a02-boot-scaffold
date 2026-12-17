package com.a02.boot.framework.crypto.replay;

import java.time.Instant;

/**
 * 请求防重放 Nonce 存储 SPI。
 *
 * <p>默认实现 {@link InMemoryReplayProtectionStore} 适用于单机部署；
 * 多实例集群部署可注册基于 Redis {@code SET NX PX} 的自定义实现覆盖默认 Bean。</p>
 */
public interface ReplayProtectionStore {

    /**
     * 原子记录一个尚未出现或已过期的 nonce。
     *
     * @param nonce     请求随机数
     * @param expiresAt 该 nonce 的过期时间点
     * @return {@code true} 表示首次出现并记录成功；{@code false} 表示有效期内已存在（检测到重放）
     */
    boolean markIfAbsent(String nonce, Instant expiresAt);
}
