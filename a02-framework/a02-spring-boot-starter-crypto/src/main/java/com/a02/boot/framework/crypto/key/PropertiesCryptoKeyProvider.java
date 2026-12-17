package com.a02.boot.framework.crypto.key;

import com.a02.boot.framework.crypto.config.CryptoProperties;
import com.a02.boot.framework.crypto.core.CryptoErrorCode;
import com.a02.boot.framework.crypto.core.CryptoException;
import com.a02.boot.framework.crypto.core.CryptoKeyUtils;
import org.springframework.util.StringUtils;

import java.security.PrivateKey;
import java.security.PublicKey;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * 基于 {@link CryptoProperties} 的默认密钥提供器。
 *
 * <p>在构造阶段即完成全部 PEM/Base64 解析与 RSA 2048 位强度校验（fail-fast），
 * 运行期仅做不可变 Map 查表，无重复密钥解析开销且线程安全。</p>
 */
public class PropertiesCryptoKeyProvider implements CryptoKeyProvider {

    private final Map<String, PrivateKey> serverPrivateKeys;
    private final Map<String, PublicKey> serverPublicKeys;
    private final String defaultServerKeyId;
    private final PrivateKey defaultServerPrivateKey;
    private final PublicKey defaultServerPublicKey;

    private final Map<String, PublicKey> clientPublicKeys;
    private final String defaultClientKeyId;
    private final PublicKey defaultClientPublicKey;

    public PropertiesCryptoKeyProvider(CryptoProperties properties) {
        if (properties == null) {
            throw new IllegalArgumentException("properties must not be null");
        }

        Map<String, PrivateKey> parsedServerPriv = new LinkedHashMap<>();
        Map<String, PublicKey> parsedServerPub = new LinkedHashMap<>();
        if (properties.getServerKeys() != null) {
            for (Map.Entry<String, CryptoProperties.ServerKeyPair> entry : properties.getServerKeys().entrySet()) {
                String keyId = normalizeKeyId(entry.getKey(), "a02.crypto.server-keys");
                CryptoProperties.ServerKeyPair pair = entry.getValue();
                if (pair == null || !StringUtils.hasText(pair.getPrivateKey())) {
                    throw new CryptoException(CryptoErrorCode.KEY_CONFIG_ERROR,
                            "服务端密钥 [" + keyId + "] 缺少 privateKey 配置");
                }
                parsedServerPriv.put(keyId, CryptoKeyUtils.parseRsaPrivateKey(pair.getPrivateKey()));
                if (StringUtils.hasText(pair.getPublicKey())) {
                    parsedServerPub.put(keyId, CryptoKeyUtils.parseRsaPublicKey(pair.getPublicKey()));
                }
            }
        }

        PrivateKey standaloneServerPriv = StringUtils.hasText(properties.getServerPrivateKey())
                ? CryptoKeyUtils.parseRsaPrivateKey(properties.getServerPrivateKey())
                : null;
        PublicKey standaloneServerPub = StringUtils.hasText(properties.getServerPublicKey())
                ? CryptoKeyUtils.parseRsaPublicKey(properties.getServerPublicKey())
                : null;

        String configuredDefaultServerKeyId = trimToNull(properties.getDefaultServerKeyId());
        if (configuredDefaultServerKeyId != null) {
            if (!parsedServerPriv.containsKey(configuredDefaultServerKeyId)) {
                if (standaloneServerPriv != null) {
                    parsedServerPriv.put(configuredDefaultServerKeyId, standaloneServerPriv);
                    if (standaloneServerPub != null) {
                        parsedServerPub.put(configuredDefaultServerKeyId, standaloneServerPub);
                    }
                } else {
                    throw new CryptoException(CryptoErrorCode.KEY_CONFIG_ERROR,
                            "default-server-key-id [" + configuredDefaultServerKeyId + "] 未在 server-keys 或 server-private-key 中配置");
                }
            }
            this.defaultServerKeyId = configuredDefaultServerKeyId;
            this.defaultServerPrivateKey = parsedServerPriv.get(configuredDefaultServerKeyId);
            this.defaultServerPublicKey = parsedServerPub.get(configuredDefaultServerKeyId);
        } else if (standaloneServerPriv != null) {
            this.defaultServerKeyId = null;
            this.defaultServerPrivateKey = standaloneServerPriv;
            this.defaultServerPublicKey = standaloneServerPub;
        } else if (parsedServerPriv.size() == 1) {
            Map.Entry<String, PrivateKey> only = parsedServerPriv.entrySet().iterator().next();
            this.defaultServerKeyId = only.getKey();
            this.defaultServerPrivateKey = only.getValue();
            this.defaultServerPublicKey = parsedServerPub.get(only.getKey());
        } else {
            this.defaultServerKeyId = null;
            this.defaultServerPrivateKey = null;
            this.defaultServerPublicKey = standaloneServerPub;
        }

        this.serverPrivateKeys = Collections.unmodifiableMap(parsedServerPriv);
        this.serverPublicKeys = Collections.unmodifiableMap(parsedServerPub);

        Map<String, PublicKey> parsedClientPub = new LinkedHashMap<>();
        if (properties.getClientKeys() != null) {
            for (Map.Entry<String, String> entry : properties.getClientKeys().entrySet()) {
                String keyId = normalizeKeyId(entry.getKey(), "a02.crypto.client-keys");
                parsedClientPub.put(keyId, CryptoKeyUtils.parseRsaPublicKey(entry.getValue()));
            }
        }

        PublicKey standaloneClientPub = StringUtils.hasText(properties.getClientPublicKey())
                ? CryptoKeyUtils.parseRsaPublicKey(properties.getClientPublicKey())
                : null;

        String configuredDefaultClientKeyId = trimToNull(properties.getDefaultClientKeyId());
        if (configuredDefaultClientKeyId != null) {
            if (!parsedClientPub.containsKey(configuredDefaultClientKeyId)) {
                if (standaloneClientPub != null) {
                    parsedClientPub.put(configuredDefaultClientKeyId, standaloneClientPub);
                } else {
                    throw new CryptoException(CryptoErrorCode.KEY_CONFIG_ERROR,
                            "default-client-key-id [" + configuredDefaultClientKeyId + "] 未在 client-keys 或 client-public-key 中配置");
                }
            }
            this.defaultClientKeyId = configuredDefaultClientKeyId;
            this.defaultClientPublicKey = parsedClientPub.get(configuredDefaultClientKeyId);
        } else if (standaloneClientPub != null) {
            this.defaultClientKeyId = null;
            this.defaultClientPublicKey = standaloneClientPub;
        } else if (parsedClientPub.size() == 1) {
            Map.Entry<String, PublicKey> only = parsedClientPub.entrySet().iterator().next();
            this.defaultClientKeyId = only.getKey();
            this.defaultClientPublicKey = only.getValue();
        } else {
            this.defaultClientKeyId = null;
            this.defaultClientPublicKey = null;
        }

        this.clientPublicKeys = Collections.unmodifiableMap(parsedClientPub);
    }

    @Override
    public PrivateKey resolveServerPrivateKey(String keyId) {
        String normalized = trimToNull(keyId);
        if (normalized != null) {
            PrivateKey key = serverPrivateKeys.get(normalized);
            if (key == null) {
                throw new CryptoException(CryptoErrorCode.UNKNOWN_KEY_ID,
                        "未找到对应的服务端私钥 keyId: " + normalized);
            }
            return key;
        }
        if (defaultServerPrivateKey == null) {
            throw new CryptoException(CryptoErrorCode.KEY_CONFIG_ERROR,
                    "未配置默认服务端 RSA 私钥，请检查 a02.crypto.server-private-key 或 a02.crypto.default-server-key-id");
        }
        return defaultServerPrivateKey;
    }

    @Override
    public PublicKey resolveClientPublicKey(String keyId) {
        String normalized = trimToNull(keyId);
        if (normalized != null) {
            PublicKey key = clientPublicKeys.get(normalized);
            if (key == null) {
                throw new CryptoException(CryptoErrorCode.UNKNOWN_KEY_ID,
                        "未找到对应的客户端公钥 keyId: " + normalized);
            }
            return key;
        }
        if (defaultClientPublicKey == null) {
            throw new CryptoException(CryptoErrorCode.KEY_CONFIG_ERROR,
                    "未配置默认客户端 RSA 公钥，请检查 a02.crypto.client-public-key 或 a02.crypto.default-client-key-id");
        }
        return defaultClientPublicKey;
    }

    @Override
    public Optional<String> defaultServerKeyId() {
        return Optional.ofNullable(defaultServerKeyId);
    }

    @Override
    public Optional<String> defaultClientKeyId() {
        return Optional.ofNullable(defaultClientKeyId);
    }

    @Override
    public Optional<PublicKey> resolveServerPublicKey(String keyId) {
        String normalized = trimToNull(keyId);
        if (normalized != null) {
            return Optional.ofNullable(serverPublicKeys.get(normalized));
        }
        return Optional.ofNullable(defaultServerPublicKey);
    }

    private static String normalizeKeyId(String keyId, String configPath) {
        String trimmed = trimToNull(keyId);
        if (trimmed == null) {
            throw new CryptoException(CryptoErrorCode.KEY_CONFIG_ERROR, configPath + " 中存在空白 keyId");
        }
        return trimmed;
    }

    private static String trimToNull(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }
}
