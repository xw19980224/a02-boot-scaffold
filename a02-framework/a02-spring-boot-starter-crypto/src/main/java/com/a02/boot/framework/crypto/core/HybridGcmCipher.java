package com.a02.boot.framework.crypto.core;

import com.a02.boot.framework.crypto.model.CryptoPayload;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.spec.MGF1ParameterSpec;
import java.util.Arrays;
import java.util.Base64;

/**
 * HYBRID_GCM（RSA-OAEP-SHA256 + AES-GCM）混合加解密核心实现。
 *
 * <p>设计要点：</p>
 * <ul>
 *     <li>每次加密均使用 {@link SecureRandom} 生成独立的一次性 AES 密钥（默认 256 位）与 12 字节 GCM IV。</li>
 *     <li>RSA 密钥封装显式传入 {@link OAEPParameterSpec}（SHA-256 + MGF1-SHA256），避免 SunJCE 默认将 MGF1 退化为 SHA-1 导致与 WebCrypto/OpenSSL 不兼容。</li>
 *     <li>将 {@code alg}、{@code keyId}、{@code timestamp}、{@code nonce} 长度前缀编码后绑定为 GCM AAD，防止信封元数据被篡改。</li>
 *     <li>每次调用独立创建 {@link Cipher} 实例，无共享可变状态，线程安全；临时 AES 密钥字节数组在 {@code finally} 中清零。</li>
 * </ul>
 */
public class HybridGcmCipher {

    /** 默认 AES 密钥位数 */
    public static final int DEFAULT_AES_KEY_SIZE = 256;

    /** NIST SP 800-38D 推荐的 96 位（12 字节）GCM IV 长度 */
    public static final int GCM_IV_LENGTH_BYTES = 12;

    /** GCM 认证标签长度（128 位 / 16 字节） */
    public static final int GCM_TAG_LENGTH_BITS = 128;
    public static final int GCM_TAG_LENGTH_BYTES = GCM_TAG_LENGTH_BITS / 8;

    private static final String RSA_OAEP_TRANSFORMATION = "RSA/ECB/OAEPWithSHA-256AndMGF1Padding";
    private static final String AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding";
    private static final String AES_ALGORITHM = "AES";
    private static final OAEPParameterSpec OAEP_SHA256_SPEC = new OAEPParameterSpec(
            "SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT);

    private final int aesKeyBytesLength;
    private final SecureRandom secureRandom;

    public HybridGcmCipher() {
        this(DEFAULT_AES_KEY_SIZE);
    }

    public HybridGcmCipher(int aesKeySizeBits) {
        this(aesKeySizeBits, new SecureRandom());
    }

    HybridGcmCipher(int aesKeySizeBits, SecureRandom secureRandom) {
        if (!isValidAesKeySizeBits(aesKeySizeBits)) {
            throw new IllegalArgumentException("AES key size must be 128, 192, or 256 bits, got: " + aesKeySizeBits);
        }
        if (secureRandom == null) {
            throw new IllegalArgumentException("secureRandom must not be null");
        }
        this.aesKeyBytesLength = aesKeySizeBits / 8;
        this.secureRandom = secureRandom;
    }

    /**
     * 使用接收方 RSA 公钥加密明文字节数组（不附带 keyId/timestamp/nonce）。
     */
    public CryptoPayload encrypt(byte[] plaintext, PublicKey recipientPublicKey) {
        return encrypt(plaintext, recipientPublicKey, null, null, null);
    }

    /**
     * 使用接收方 RSA 公钥加密明文字节数组，并将元数据绑定至 GCM AAD。
     *
     * @param plaintext          业务明文字节
     * @param recipientPublicKey 接收方 RSA 公钥（至少 2048 位）
     * @param keyId              密钥标识，可为 null
     * @param timestamp          时间戳（毫秒），可为 null
     * @param nonce              请求随机数，可为 null
     * @return 加密信封
     */
    public CryptoPayload encrypt(byte[] plaintext,
                                 PublicKey recipientPublicKey,
                                 String keyId,
                                 Long timestamp,
                                 String nonce) {
        if (plaintext == null) {
            throw new IllegalArgumentException("plaintext must not be null");
        }
        CryptoKeyUtils.validateRsaPublicKey(recipientPublicKey);

        byte[] aesKeyBytes = new byte[aesKeyBytesLength];
        byte[] iv = new byte[GCM_IV_LENGTH_BYTES];
        secureRandom.nextBytes(aesKeyBytes);
        secureRandom.nextBytes(iv);

        try {
            byte[] aad = buildAad(CryptoPayload.ALGORITHM_HYBRID_GCM, keyId, timestamp, nonce);

            Cipher aesCipher = Cipher.getInstance(AES_GCM_TRANSFORMATION);
            aesCipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(aesKeyBytes, AES_ALGORITHM),
                    new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));
            aesCipher.updateAAD(aad);
            byte[] ciphertext = aesCipher.doFinal(plaintext);

            Cipher rsaCipher = Cipher.getInstance(RSA_OAEP_TRANSFORMATION);
            rsaCipher.init(Cipher.ENCRYPT_MODE, recipientPublicKey, OAEP_SHA256_SPEC);
            byte[] encryptedKey = rsaCipher.doFinal(aesKeyBytes);

            Base64.Encoder encoder = Base64.getEncoder();
            return CryptoPayload.builder()
                    .alg(CryptoPayload.ALGORITHM_HYBRID_GCM)
                    .keyId(keyId)
                    .encryptedKey(encoder.encodeToString(encryptedKey))
                    .iv(encoder.encodeToString(iv))
                    .ciphertext(encoder.encodeToString(ciphertext))
                    .timestamp(timestamp)
                    .nonce(nonce)
                    .build();
        } catch (GeneralSecurityException ex) {
            throw new CryptoException(CryptoErrorCode.ENCRYPT_FAILED, "HYBRID_GCM 加密失败", ex);
        } finally {
            Arrays.fill(aesKeyBytes, (byte) 0);
        }
    }

    /**
     * 使用接收方 RSA 私钥解密 HYBRID_GCM 信封并验证 GCM 认证标签与 AAD。
     *
     * @param payload             加密信封
     * @param recipientPrivateKey 接收方 RSA 私钥（至少 2048 位）
     * @return 解密后的明文字节
     */
    public byte[] decrypt(CryptoPayload payload, PrivateKey recipientPrivateKey) {
        validatePayloadStructure(payload);
        CryptoKeyUtils.validateRsaPrivateKey(recipientPrivateKey);

        byte[] encryptedKey = decodeBase64Field(payload.getEncryptedKey(), "encryptedKey");
        byte[] iv = decodeBase64Field(payload.getIv(), "iv");
        byte[] ciphertext = decodeBase64Field(payload.getCiphertext(), "ciphertext");

        if (iv.length != GCM_IV_LENGTH_BYTES) {
            throw new CryptoException(CryptoErrorCode.INVALID_PAYLOAD,
                    "GCM IV 长度非法，期望 " + GCM_IV_LENGTH_BYTES + " 字节，实际 " + iv.length + " 字节");
        }
        if (ciphertext.length < GCM_TAG_LENGTH_BYTES) {
            throw new CryptoException(CryptoErrorCode.INVALID_PAYLOAD,
                    "GCM 密文长度不足，至少需要 " + GCM_TAG_LENGTH_BYTES + " 字节认证标签");
        }

        byte[] aesKeyBytes = null;
        try {
            Cipher rsaCipher = Cipher.getInstance(RSA_OAEP_TRANSFORMATION);
            rsaCipher.init(Cipher.DECRYPT_MODE, recipientPrivateKey, OAEP_SHA256_SPEC);
            aesKeyBytes = rsaCipher.doFinal(encryptedKey);

            if (!isValidAesKeyBytesLength(aesKeyBytes.length)) {
                throw new CryptoException(CryptoErrorCode.DECRYPT_FAILED,
                        "解封后的 AES 密钥长度非法: " + (aesKeyBytes.length * 8) + " bits");
            }

            byte[] aad = buildAad(payload.getAlg(), payload.getKeyId(), payload.getTimestamp(), payload.getNonce());

            Cipher aesCipher = Cipher.getInstance(AES_GCM_TRANSFORMATION);
            aesCipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(aesKeyBytes, AES_ALGORITHM),
                    new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));
            aesCipher.updateAAD(aad);
            return aesCipher.doFinal(ciphertext);
        } catch (CryptoException ex) {
            throw ex;
        } catch (GeneralSecurityException ex) {
            throw new CryptoException(CryptoErrorCode.DECRYPT_FAILED, "HYBRID_GCM 解密或认证标签校验失败", ex);
        } finally {
            if (aesKeyBytes != null) {
                Arrays.fill(aesKeyBytes, (byte) 0);
            }
        }
    }

    /**
     * 生成随机 URL-safe Base64 nonce（128 位熵）。
     */
    public String generateNonce() {
        byte[] bytes = new byte[16];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * 校验信封基础字段是否完整且算法匹配。
     */
    public static void validatePayloadStructure(CryptoPayload payload) {
        if (payload == null) {
            throw new CryptoException(CryptoErrorCode.INVALID_PAYLOAD, "加密信封不能为空");
        }
        if (!CryptoPayload.ALGORITHM_HYBRID_GCM.equals(payload.getAlg())) {
            throw new CryptoException(CryptoErrorCode.INVALID_PAYLOAD,
                    "不支持的加密算法: " + payload.getAlg());
        }
        if (isBlank(payload.getEncryptedKey()) || isBlank(payload.getIv()) || isBlank(payload.getCiphertext())) {
            throw new CryptoException(CryptoErrorCode.INVALID_PAYLOAD, "加密信封缺少必要字段（encryptedKey/iv/ciphertext）");
        }
    }

    /**
     * 构造长度前缀编码的规范化 GCM AAD，消除分隔符歧义。
     */
    static byte[] buildAad(String alg, String keyId, Long timestamp, String nonce) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream(64);
             DataOutputStream data = new DataOutputStream(out)) {
            writeNullableString(data, alg);
            writeNullableString(data, keyId);
            if (timestamp == null) {
                data.writeBoolean(false);
            } else {
                data.writeBoolean(true);
                data.writeLong(timestamp);
            }
            writeNullableString(data, nonce);
            data.flush();
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Unexpected IOException while building GCM AAD", ex);
        }
    }

    private static void writeNullableString(DataOutputStream data, String value) throws IOException {
        if (value == null) {
            data.writeInt(-1);
        } else {
            byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
            data.writeInt(bytes.length);
            data.write(bytes);
        }
    }

    private static byte[] decodeBase64Field(String value, String fieldName) {
        try {
            return Base64.getDecoder().decode(value.trim());
        } catch (IllegalArgumentException ex) {
            throw new CryptoException(CryptoErrorCode.INVALID_PAYLOAD, "字段 " + fieldName + " 不是有效的 Base64 编码", ex);
        }
    }

    private static boolean isValidAesKeySizeBits(int bits) {
        return bits == 128 || bits == 192 || bits == 256;
    }

    private static boolean isValidAesKeyBytesLength(int bytes) {
        return bytes == 16 || bytes == 24 || bytes == 32;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
