package com.a02.boot.framework.crypto.config;

import com.a02.boot.framework.crypto.core.HybridGcmCipher;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 请求响应 HYBRID_GCM 加解密配置属性。
 *
 * <p>默认 {@code enabled = false}（显式开启后生效），避免仅引入依赖但未配置密钥时阻塞应用启动。
 * 生产环境建议通过环境变量注入 PEM 或 Base64 密钥，切勿提交明文私钥到代码仓库。</p>
 */
@Data
@ConfigurationProperties(prefix = "a02.crypto")
public class CryptoProperties {

    /**
     * 是否启用请求响应加解密自动配置（默认：false）
     */
    private boolean enabled = false;

    /**
     * 临时 AES 会话密钥位数，仅允许 128、192 或 256（默认：256）
     */
    private int aesKeySize = HybridGcmCipher.DEFAULT_AES_KEY_SIZE;

    /**
     * 是否全局允许明文请求透传（默认：false，强制要求加密信封以防降级攻击）
     */
    private boolean allowPlaintextRequest = false;

    /**
     * 允许读取的最大请求体字节数（默认：1 MiB，防止超大密文引发内存耗尽）
     */
    private int maxPayloadBytes = 1024 * 1024;

    /**
     * 客户端在请求头中传递响应加密公钥标识（keyId）的头名称
     */
    private String clientKeyIdHeader = "X-Crypto-Client-Key-Id";

    /**
     * 默认服务端密钥标识（用于多密钥轮换场景，可选）
     */
    private String defaultServerKeyId;

    /**
     * 默认服务端 RSA 私钥（PKCS#8，支持 PEM 或单行 Base64，至少 2048 位）
     */
    private String serverPrivateKey;

    /**
     * 默认服务端 RSA 公钥（X.509，支持 PEM 或单行 Base64，可选，用于对外下发或自检）
     */
    private String serverPublicKey;

    /**
     * 服务端多密钥配置（keyId -> 密钥对），支持平滑密钥轮换
     */
    private Map<String, ServerKeyPair> serverKeys = new LinkedHashMap<>();

    /**
     * 默认客户端密钥标识（用于多客户端响应加密场景，可选）
     */
    private String defaultClientKeyId;

    /**
     * 默认客户端 RSA 公钥（X.509，用于加密响应体，至少 2048 位）
     */
    private String clientPublicKey;

    /**
     * 多客户端公钥配置（clientKeyId -> X.509 RSA 公钥）
     */
    private Map<String, String> clientKeys = new LinkedHashMap<>();

    /**
     * 请求防重放配置
     */
    private Replay replay = new Replay();

    /**
     * 服务端密钥对配置项。
     */
    @Data
    public static class ServerKeyPair {

        /** 服务端 RSA 私钥（PKCS#8，PEM 或 Base64，必填） */
        private String privateKey;

        /** 服务端 RSA 公钥（X.509，PEM 或 Base64，可选） */
        private String publicKey;
    }

    /**
     * 防重放（时间戳窗口 + Nonce 去重）配置项。
     */
    @Data
    public static class Replay {

        /** 是否启用时间戳窗口与 Nonce 防重放校验（默认：true） */
        private boolean enabled = true;

        /** 允许的客户端与服务端时钟偏差窗口（默认：5 分钟） */
        private Duration timestampWindow = Duration.ofMinutes(5);

        /** 内存防重放缓存上限（默认：100000，防止内存无限增长） */
        private int maxCacheSize = 100_000;
    }
}
