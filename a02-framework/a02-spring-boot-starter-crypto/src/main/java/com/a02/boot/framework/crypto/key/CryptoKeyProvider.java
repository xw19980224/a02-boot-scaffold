package com.a02.boot.framework.crypto.key;

import java.security.PrivateKey;
import java.security.PublicKey;
import java.util.Optional;

/**
 * 加解密密钥解析 SPI。
 *
 * <p>默认实现 {@link PropertiesCryptoKeyProvider} 从 {@code a02.crypto.*} 配置读取并缓存 RSA 密钥；
 * 业务方可注册自定义 Bean 覆盖，以对接 KMS、数据库或按租户/设备动态分发密钥。</p>
 */
public interface CryptoKeyProvider {

    /**
     * 按密钥标识解析用于解密请求的服务端 RSA 私钥。
     *
     * @param keyId 信封中的密钥标识，可为 null 或空白（使用默认服务端私钥）
     * @return 服务端 RSA 私钥
     */
    PrivateKey resolveServerPrivateKey(String keyId);

    /**
     * 按密钥标识解析用于加密响应的客户端 RSA 公钥。
     *
     * @param keyId 注解或请求头指定的客户端密钥标识，可为 null 或空白（使用默认客户端公钥）
     * @return 客户端 RSA 公钥
     */
    PublicKey resolveClientPublicKey(String keyId);

    /**
     * 返回默认服务端密钥标识（未配置时为空）。
     */
    default Optional<String> defaultServerKeyId() {
        return Optional.empty();
    }

    /**
     * 返回默认客户端密钥标识（未配置时为空）。
     */
    default Optional<String> defaultClientKeyId() {
        return Optional.empty();
    }

    /**
     * 按密钥标识返回服务端 RSA 公钥（可用于对外提供公钥查询接口）。
     */
    default Optional<PublicKey> resolveServerPublicKey(String keyId) {
        return Optional.empty();
    }
}
