package com.a02.boot.framework.crypto.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * HYBRID_GCM 混合加解密传输信封。
 *
 * <p>采用 RSA-OAEP-SHA256 包裹一次性 AES-GCM 会话密钥，再以 AES-GCM（96 位随机 IV、128 位认证标签）
 * 对业务明文加密；{@code alg}、{@code keyId}、{@code timestamp}、{@code nonce} 均作为 GCM AAD
 * 参与完整性认证，任何字段被篡改都会导致解密认证失败。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class CryptoPayload {

    /** 固定算法标识 */
    public static final String ALGORITHM_HYBRID_GCM = "HYBRID_GCM";

    /** 算法标识，固定为 {@link #ALGORITHM_HYBRID_GCM} */
    private String alg;

    /** 密钥标识（用于多密钥轮换或多客户端区分，可选） */
    private String keyId;

    /** Base64 编码的 RSA-OAEP-SHA256 加密后的临时 AES 密钥 */
    private String encryptedKey;

    /** Base64 编码的 12 字节随机 GCM IV */
    private String iv;

    /** Base64 编码的 AES-GCM 密文（末尾含 16 字节认证标签） */
    private String ciphertext;

    /** 发送时间戳（毫秒，防重放开启时必填并参与 AAD 认证） */
    private Long timestamp;

    /** 请求唯一随机数（防重放开启时必填并参与 AAD 认证） */
    private String nonce;
}
