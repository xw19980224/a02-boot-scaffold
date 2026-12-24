package com.a02.boot.framework.crypto.key;

import com.a02.boot.framework.crypto.config.CryptoProperties;
import com.a02.boot.framework.crypto.core.CryptoErrorCode;
import com.a02.boot.framework.crypto.core.CryptoException;
import com.a02.boot.framework.crypto.core.CryptoKeyUtils;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.security.KeyPair;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PropertiesCryptoKeyProviderTest {

    private static KeyPair serverV1;
    private static KeyPair serverV2;
    private static KeyPair clientIos;
    private static KeyPair clientWeb;

    @BeforeAll
    static void setUpKeys() {
        serverV1 = CryptoKeyUtils.generateRsaKeyPair(2048);
        serverV2 = CryptoKeyUtils.generateRsaKeyPair(2048);
        clientIos = CryptoKeyUtils.generateRsaKeyPair(2048);
        clientWeb = CryptoKeyUtils.generateRsaKeyPair(2048);
    }

    @Test
    void supportsKeyRotationAndMultiClientKeys() {
        CryptoProperties props = new CryptoProperties();
        props.setDefaultServerKeyId("v2");
        CryptoProperties.ServerKeyPair kp1 = new CryptoProperties.ServerKeyPair();
        kp1.setPrivateKey(CryptoKeyUtils.encodeKeyToBase64(serverV1.getPrivate()));
        kp1.setPublicKey(CryptoKeyUtils.encodeKeyToBase64(serverV1.getPublic()));
        CryptoProperties.ServerKeyPair kp2 = new CryptoProperties.ServerKeyPair();
        kp2.setPrivateKey(CryptoKeyUtils.encodeKeyToBase64(serverV2.getPrivate()));
        kp2.setPublicKey(CryptoKeyUtils.encodeKeyToBase64(serverV2.getPublic()));
        props.setServerKeys(new LinkedHashMap<>(Map.of("v1", kp1, "v2", kp2)));

        props.setDefaultClientKeyId("web");
        props.setClientKeys(new LinkedHashMap<>(Map.of(
                "ios", CryptoKeyUtils.encodeKeyToBase64(clientIos.getPublic()),
                "web", CryptoKeyUtils.encodeKeyToBase64(clientWeb.getPublic())
        )));

        PropertiesCryptoKeyProvider provider = new PropertiesCryptoKeyProvider(props);

        assertEquals(serverV2.getPrivate(), provider.resolveServerPrivateKey(null));
        assertEquals(serverV1.getPrivate(), provider.resolveServerPrivateKey("v1"));
        assertEquals(serverV2.getPrivate(), provider.resolveServerPrivateKey("v2"));
        assertEquals(serverV2.getPublic(), provider.resolveServerPublicKey(null).orElseThrow());
        assertEquals(serverV1.getPublic(), provider.resolveServerPublicKey("v1").orElseThrow());
        assertEquals("v2", provider.defaultServerKeyId().orElseThrow());

        assertEquals(clientWeb.getPublic(), provider.resolveClientPublicKey(null));
        assertEquals(clientIos.getPublic(), provider.resolveClientPublicKey("ios"));
        assertEquals("web", provider.defaultClientKeyId().orElseThrow());
    }

    @Test
    void rejectsUnknownKeyIdAndMissingDefaultKey() {
        CryptoProperties props = new CryptoProperties();
        props.setServerPrivateKey(CryptoKeyUtils.encodeKeyToBase64(serverV1.getPrivate()));
        PropertiesCryptoKeyProvider provider = new PropertiesCryptoKeyProvider(props);

        CryptoException unknownServer = assertThrows(CryptoException.class,
                () -> provider.resolveServerPrivateKey("unknown"));
        assertEquals(CryptoErrorCode.UNKNOWN_KEY_ID, unknownServer.getErrorCode());

        CryptoException missingClient = assertThrows(CryptoException.class,
                () -> provider.resolveClientPublicKey(null));
        assertEquals(CryptoErrorCode.KEY_CONFIG_ERROR, missingClient.getErrorCode());
    }

    @Test
    void failsFastOnMissingDefaultKeyIdTargetOrMalformedKey() {
        CryptoProperties missingTarget = new CryptoProperties();
        missingTarget.setDefaultServerKeyId("v9");
        CryptoException ex = assertThrows(CryptoException.class, () -> new PropertiesCryptoKeyProvider(missingTarget));
        assertEquals(CryptoErrorCode.KEY_CONFIG_ERROR, ex.getErrorCode());

        CryptoProperties malformed = new CryptoProperties();
        malformed.setServerPrivateKey("not-a-valid-key");
        CryptoException malformedEx = assertThrows(CryptoException.class, () -> new PropertiesCryptoKeyProvider(malformed));
        assertEquals(CryptoErrorCode.KEY_CONFIG_ERROR, malformedEx.getErrorCode());
    }
}
