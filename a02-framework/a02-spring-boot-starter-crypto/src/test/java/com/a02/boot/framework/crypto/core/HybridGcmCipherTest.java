package com.a02.boot.framework.crypto.core;

import com.a02.boot.framework.crypto.model.CryptoPayload;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import javax.crypto.Cipher;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.spec.MGF1ParameterSpec;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class HybridGcmCipherTest {

    private static KeyPair serverKeyPair;
    private static KeyPair otherKeyPair;

    @BeforeAll
    static void setUpKeys() {
        serverKeyPair = CryptoKeyUtils.generateRsaKeyPair(2048);
        otherKeyPair = CryptoKeyUtils.generateRsaKeyPair(2048);
    }

    @ParameterizedTest
    @ValueSource(ints = {128, 192, 256})
    void encryptAndDecryptRoundTripAcrossSupportedAesKeySizes(int aesKeySize) {
        HybridGcmCipher cipher = new HybridGcmCipher(aesKeySize);
        byte[] plaintext = "{\"user\":\"张三\",\"note\":\"A02 HYBRID_GCM 测试 🔐\"}".getBytes(StandardCharsets.UTF_8);

        CryptoPayload payload = cipher.encrypt(plaintext, serverKeyPair.getPublic(), "v1", 1735000000000L, "nonce-1");
        byte[] decrypted = cipher.decrypt(payload, serverKeyPair.getPrivate());

        assertEquals(CryptoPayload.ALGORITHM_HYBRID_GCM, payload.getAlg());
        assertEquals("v1", payload.getKeyId());
        assertArrayEquals(plaintext, decrypted);
    }

    @Test
    void supportsLargePayloadBeyondRsaBlockSize() {
        HybridGcmCipher cipher = new HybridGcmCipher();
        byte[] largePlaintext = "A02-BOOT-CRYPTO-".repeat(4096).getBytes(StandardCharsets.UTF_8);

        CryptoPayload payload = cipher.encrypt(largePlaintext, serverKeyPair.getPublic());
        assertArrayEquals(largePlaintext, cipher.decrypt(payload, serverKeyPair.getPrivate()));
    }

    @Test
    void eachEncryptionUsesFreshKeyAndIv() {
        HybridGcmCipher cipher = new HybridGcmCipher();
        byte[] plaintext = "same-plaintext".getBytes(StandardCharsets.UTF_8);

        CryptoPayload first = cipher.encrypt(plaintext, serverKeyPair.getPublic());
        CryptoPayload second = cipher.encrypt(plaintext, serverKeyPair.getPublic());

        assertNotEquals(first.getIv(), second.getIv());
        assertNotEquals(first.getEncryptedKey(), second.getEncryptedKey());
        assertNotEquals(first.getCiphertext(), second.getCiphertext());
    }

    @Test
    void usesStandardOaepSha256WithMgf1Sha256ForCrossPlatformInteroperability() throws Exception {
        HybridGcmCipher cipher = new HybridGcmCipher(256);
        CryptoPayload payload = cipher.encrypt("interop".getBytes(StandardCharsets.UTF_8), serverKeyPair.getPublic());

        OAEPParameterSpec explicitSpec = new OAEPParameterSpec(
                "SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT);
        Cipher rsa = Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding");
        rsa.init(Cipher.DECRYPT_MODE, serverKeyPair.getPrivate(), explicitSpec);
        byte[] aesKey = rsa.doFinal(Base64.getDecoder().decode(payload.getEncryptedKey()));

        assertEquals(32, aesKey.length);
    }

    @Test
    void detectsTamperingOnCiphertextAndAllAadBoundMetadata() {
        HybridGcmCipher cipher = new HybridGcmCipher();
        byte[] plaintext = "sensitive-order-amount".getBytes(StandardCharsets.UTF_8);
        CryptoPayload valid = cipher.encrypt(plaintext, serverKeyPair.getPublic(), "k1", 1735000000000L, "n1");

        // 篡改密文字节
        byte[] rawCiphertext = Base64.getDecoder().decode(valid.getCiphertext());
        rawCiphertext[0] ^= 0x01;
        CryptoPayload tamperedCiphertext = copyWith(valid, valid.getKeyId(), valid.getTimestamp(), valid.getNonce(),
                Base64.getEncoder().encodeToString(rawCiphertext));
        assertCryptoError(CryptoErrorCode.DECRYPT_FAILED, () -> cipher.decrypt(tamperedCiphertext, serverKeyPair.getPrivate()));

        // 篡改 keyId（AAD 绑定校验）
        CryptoPayload tamperedKeyId = copyWith(valid, "k2", valid.getTimestamp(), valid.getNonce(), valid.getCiphertext());
        assertCryptoError(CryptoErrorCode.DECRYPT_FAILED, () -> cipher.decrypt(tamperedKeyId, serverKeyPair.getPrivate()));

        // 篡改 timestamp（AAD 绑定校验）
        CryptoPayload tamperedTimestamp = copyWith(valid, valid.getKeyId(), valid.getTimestamp() + 1, valid.getNonce(), valid.getCiphertext());
        assertCryptoError(CryptoErrorCode.DECRYPT_FAILED, () -> cipher.decrypt(tamperedTimestamp, serverKeyPair.getPrivate()));

        // 篡改 nonce（AAD 绑定校验）
        CryptoPayload tamperedNonce = copyWith(valid, valid.getKeyId(), valid.getTimestamp(), "n2", valid.getCiphertext());
        assertCryptoError(CryptoErrorCode.DECRYPT_FAILED, () -> cipher.decrypt(tamperedNonce, serverKeyPair.getPrivate()));

        // 使用错误的私钥
        assertCryptoError(CryptoErrorCode.DECRYPT_FAILED, () -> cipher.decrypt(valid, otherKeyPair.getPrivate()));
    }

    @Test
    void rejectsMalformedEnvelopeAndInvalidLengths() {
        HybridGcmCipher cipher = new HybridGcmCipher();
        CryptoPayload valid = cipher.encrypt("hello".getBytes(StandardCharsets.UTF_8), serverKeyPair.getPublic());

        CryptoPayload wrongAlg = CryptoPayload.builder()
                .alg("AES_ECB")
                .encryptedKey(valid.getEncryptedKey())
                .iv(valid.getIv())
                .ciphertext(valid.getCiphertext())
                .build();
        assertCryptoError(CryptoErrorCode.INVALID_PAYLOAD, () -> cipher.decrypt(wrongAlg, serverKeyPair.getPrivate()));

        CryptoPayload shortIv = CryptoPayload.builder()
                .alg(CryptoPayload.ALGORITHM_HYBRID_GCM)
                .encryptedKey(valid.getEncryptedKey())
                .iv(Base64.getEncoder().encodeToString(new byte[8]))
                .ciphertext(valid.getCiphertext())
                .build();
        assertCryptoError(CryptoErrorCode.INVALID_PAYLOAD, () -> cipher.decrypt(shortIv, serverKeyPair.getPrivate()));

        CryptoPayload truncatedCiphertext = CryptoPayload.builder()
                .alg(CryptoPayload.ALGORITHM_HYBRID_GCM)
                .encryptedKey(valid.getEncryptedKey())
                .iv(valid.getIv())
                .ciphertext(Base64.getEncoder().encodeToString(new byte[15]))
                .build();
        assertCryptoError(CryptoErrorCode.INVALID_PAYLOAD, () -> cipher.decrypt(truncatedCiphertext, serverKeyPair.getPrivate()));

        CryptoPayload badBase64 = CryptoPayload.builder()
                .alg(CryptoPayload.ALGORITHM_HYBRID_GCM)
                .encryptedKey("!!!not-base64!!!")
                .iv(valid.getIv())
                .ciphertext(valid.getCiphertext())
                .build();
        assertCryptoError(CryptoErrorCode.INVALID_PAYLOAD, () -> cipher.decrypt(badBase64, serverKeyPair.getPrivate()));
    }

    @Test
    void rejectsWeakRsaKeysAndInvalidAesKeySizes() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> new HybridGcmCipher(64));
        assertThrows(IllegalArgumentException.class, () -> CryptoKeyUtils.generateRsaKeyPair(1024));

        KeyPairGenerator weakGen = KeyPairGenerator.getInstance("RSA");
        weakGen.initialize(1024);
        KeyPair weakKeyPair = weakGen.generateKeyPair();

        HybridGcmCipher cipher = new HybridGcmCipher();
        assertCryptoError(CryptoErrorCode.KEY_CONFIG_ERROR,
                () -> cipher.encrypt("test".getBytes(StandardCharsets.UTF_8), weakKeyPair.getPublic()));
        assertCryptoError(CryptoErrorCode.KEY_CONFIG_ERROR,
                () -> CryptoKeyUtils.parseRsaPublicKey(CryptoKeyUtils.encodeKeyToBase64(weakKeyPair.getPublic())));
        assertCryptoError(CryptoErrorCode.KEY_CONFIG_ERROR,
                () -> CryptoKeyUtils.parseRsaPrivateKey(CryptoKeyUtils.encodeKeyToBase64(weakKeyPair.getPrivate())));
    }

    @Test
    void parsesPemAndEnvEscapedKeysCleanly() {
        String pubBase64 = CryptoKeyUtils.encodeKeyToBase64(serverKeyPair.getPublic());
        String privBase64 = CryptoKeyUtils.encodeKeyToBase64(serverKeyPair.getPrivate());

        String pemPublic = "-----BEGIN PUBLIC KEY-----\n" + pubBase64 + "\n-----END PUBLIC KEY-----";
        String envEscapedPrivate = "-----BEGIN PRIVATE KEY-----\\n" + privBase64 + "\\n-----END PRIVATE KEY-----";

        PublicKey parsedPub = CryptoKeyUtils.parseRsaPublicKey(pemPublic);
        PrivateKey parsedPriv = CryptoKeyUtils.parseRsaPrivateKey(envEscapedPrivate);

        HybridGcmCipher cipher = new HybridGcmCipher();
        byte[] data = "pem-env-roundtrip".getBytes(StandardCharsets.UTF_8);
        assertArrayEquals(data, cipher.decrypt(cipher.encrypt(data, parsedPub), parsedPriv));
    }

    private static CryptoPayload copyWith(CryptoPayload source, String keyId, Long timestamp, String nonce, String ciphertext) {
        return CryptoPayload.builder()
                .alg(source.getAlg())
                .keyId(keyId)
                .encryptedKey(source.getEncryptedKey())
                .iv(source.getIv())
                .ciphertext(ciphertext)
                .timestamp(timestamp)
                .nonce(nonce)
                .build();
    }

    private static void assertCryptoError(CryptoErrorCode expected, Runnable action) {
        CryptoException ex = assertThrows(CryptoException.class, action::run);
        assertEquals(expected, ex.getErrorCode());
    }
}
