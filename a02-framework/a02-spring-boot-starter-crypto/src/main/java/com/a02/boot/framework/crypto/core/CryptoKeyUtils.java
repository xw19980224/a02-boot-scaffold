package com.a02.boot.framework.crypto.core;

import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.interfaces.RSAKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.regex.Pattern;

/**
 * RSA 密钥解析、校验与生成工具。
 *
 * <p>支持标准 PEM（含环境变量中常见的字面 {@code \n} 转义）与纯 Base64（X.509 公钥 / PKCS#8 私钥），
 * 并强制校验 RSA 模长不低于 {@value #MIN_RSA_KEY_BITS} 位。</p>
 */
public final class CryptoKeyUtils {

    /** 允许的最小 RSA 密钥长度（位） */
    public static final int MIN_RSA_KEY_BITS = 2048;

    private static final String RSA_ALGORITHM = "RSA";
    private static final Pattern PEM_HEADER_FOOTER = Pattern.compile("-----+(BEGIN|END) [^-]+-----+");
    private static final Pattern LITERAL_NEWLINES = Pattern.compile("\\\\[rn]");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private CryptoKeyUtils() {
    }

    /**
     * 解析 X.509 格式的 RSA 公钥（支持 PEM 或纯 Base64）。
     *
     * @param encoded 公钥文本
     * @return 已校验强度的 RSA 公钥
     */
    public static PublicKey parseRsaPublicKey(String encoded) {
        byte[] keyBytes = decodePemOrBase64(encoded, "RSA public key");
        try {
            KeyFactory keyFactory = KeyFactory.getInstance(RSA_ALGORITHM);
            PublicKey publicKey = keyFactory.generatePublic(new X509EncodedKeySpec(keyBytes));
            validateRsaPublicKey(publicKey);
            return publicKey;
        } catch (CryptoException ex) {
            throw ex;
        } catch (GeneralSecurityException ex) {
            throw new CryptoException(CryptoErrorCode.KEY_CONFIG_ERROR, "RSA 公钥格式无效，请提供 X.509 编码的 RSA 公钥", ex);
        }
    }

    /**
     * 解析 PKCS#8 格式的 RSA 私钥（支持 PEM 或纯 Base64）。
     *
     * @param encoded 私钥文本
     * @return 已校验强度的 RSA 私钥
     */
    public static PrivateKey parseRsaPrivateKey(String encoded) {
        byte[] keyBytes = decodePemOrBase64(encoded, "RSA private key");
        try {
            KeyFactory keyFactory = KeyFactory.getInstance(RSA_ALGORITHM);
            PrivateKey privateKey = keyFactory.generatePrivate(new PKCS8EncodedKeySpec(keyBytes));
            validateRsaPrivateKey(privateKey);
            return privateKey;
        } catch (CryptoException ex) {
            throw ex;
        } catch (GeneralSecurityException ex) {
            throw new CryptoException(CryptoErrorCode.KEY_CONFIG_ERROR, "RSA 私钥格式无效，请提供 PKCS#8 编码的 RSA 私钥", ex);
        }
    }

    /**
     * 校验公钥为 RSA 且模长不低于 2048 位。
     */
    public static void validateRsaPublicKey(PublicKey publicKey) {
        if (publicKey == null) {
            throw new CryptoException(CryptoErrorCode.KEY_CONFIG_ERROR, "RSA 公钥不能为空");
        }
        validateRsaKeyStrength(publicKey, "公钥");
    }

    /**
     * 校验私钥为 RSA 且模长不低于 2048 位。
     */
    public static void validateRsaPrivateKey(PrivateKey privateKey) {
        if (privateKey == null) {
            throw new CryptoException(CryptoErrorCode.KEY_CONFIG_ERROR, "RSA 私钥不能为空");
        }
        validateRsaKeyStrength(privateKey, "私钥");
    }

    /**
     * 生成指定长度的 RSA 密钥对（至少 2048 位）。
     */
    public static KeyPair generateRsaKeyPair(int keySize) {
        if (keySize < MIN_RSA_KEY_BITS) {
            throw new IllegalArgumentException("RSA keySize must be at least " + MIN_RSA_KEY_BITS + " bits");
        }
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance(RSA_ALGORITHM);
            generator.initialize(keySize, new SecureRandom());
            return generator.generateKeyPair();
        } catch (GeneralSecurityException ex) {
            throw new CryptoException(CryptoErrorCode.KEY_CONFIG_ERROR, "生成 RSA 密钥对失败", ex);
        }
    }

    /**
     * 将密钥编码为单行 Base64 字符串（便于写入环境变量）。
     */
    public static String encodeKeyToBase64(Key key) {
        if (key == null || key.getEncoded() == null) {
            throw new IllegalArgumentException("key must not be null");
        }
        return Base64.getEncoder().encodeToString(key.getEncoded());
    }

    private static byte[] decodePemOrBase64(String encoded, String label) {
        if (encoded == null || encoded.isBlank()) {
            throw new CryptoException(CryptoErrorCode.KEY_CONFIG_ERROR, label + " 不能为空");
        }
        String normalized = LITERAL_NEWLINES.matcher(encoded).replaceAll("");
        normalized = PEM_HEADER_FOOTER.matcher(normalized).replaceAll("");
        normalized = WHITESPACE.matcher(normalized).replaceAll("");
        if (normalized.isEmpty()) {
            throw new CryptoException(CryptoErrorCode.KEY_CONFIG_ERROR, label + " 内容为空");
        }
        try {
            return Base64.getDecoder().decode(normalized);
        } catch (IllegalArgumentException ex) {
            throw new CryptoException(CryptoErrorCode.KEY_CONFIG_ERROR, label + " 不是有效的 Base64/PEM 编码", ex);
        }
    }

    private static void validateRsaKeyStrength(Key key, String role) {
        if (!(key instanceof RSAKey rsaKey)) {
            throw new CryptoException(CryptoErrorCode.KEY_CONFIG_ERROR, "仅支持 RSA " + role + "，实际算法: " + key.getAlgorithm());
        }
        int bitLength = rsaKey.getModulus().bitLength();
        if (bitLength < MIN_RSA_KEY_BITS) {
            throw new CryptoException(CryptoErrorCode.KEY_CONFIG_ERROR,
                    "RSA " + role + "长度不足，要求至少 " + MIN_RSA_KEY_BITS + " 位，实际为 " + bitLength + " 位");
        }
    }
}
