package com.a02.boot.framework.redis.config;

import com.a02.boot.framework.redis.config.properties.RedissonProperties;
import com.fasterxml.jackson.databind.exc.InvalidTypeIdException;
import org.junit.jupiter.api.Test;
import org.redisson.client.codec.Codec;
import org.redisson.client.handler.State;
import org.redisson.config.Config;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RedisNumericCodecTest {

    private final Codec codec = createCodec();

    private static Codec createCodec() {
        Config config = new Config();
        new RedisAutoConfiguration().redissonCustomizer(new RedissonProperties()).customize(config);
        return config.getCodec();
    }

    @Test
    void bucketPreservesAmountAndScale() throws IOException {
        BigDecimal amount = new BigDecimal("1234567890123456.70");
        var data = codec.getValueEncoder().encode(amount);
        try {
            assertEquals(amount, codec.getValueDecoder().decode(data, new State()));
        } finally {
            data.release();
        }
    }

    @Test
    void hashValuePreservesNumericTypesInsideLists() throws IOException {
        var numbers = new ArrayList<>(List.of((byte) 1, (short) 2, 42L, 1.25f,
                new BigInteger("9223372036854775808"), new BigDecimal("15.00")));
        assertEquals(numbers, roundTripHashValue(numbers));
    }

    @Test
    void otherTypesInTheSamePackagesRemainRestricted() {
        assertThrows(InvalidTypeIdException.class,
                () -> roundTripHashValue(new ArrayList<>(List.of(RoundingMode.HALF_UP))));
        assertThrows(InvalidTypeIdException.class,
                () -> roundTripHashValue(new ArrayList<>(List.of(new StringBuilder("text")))));
    }

    private Object roundTripHashValue(Object value) throws IOException {
        var data = codec.getMapValueEncoder().encode(value);
        try {
            return codec.getMapValueDecoder().decode(data, new State());
        } finally {
            data.release();
        }
    }
}
