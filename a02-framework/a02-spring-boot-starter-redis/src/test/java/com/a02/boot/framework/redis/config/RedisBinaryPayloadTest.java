package com.a02.boot.framework.redis.config;

import com.a02.boot.framework.common.domain.ApiResponse;
import com.a02.boot.framework.redis.config.properties.RedissonProperties;
import com.fasterxml.jackson.databind.exc.InvalidTypeIdException;
import io.netty.buffer.ByteBuf;
import org.junit.jupiter.api.Test;
import org.redisson.client.codec.Codec;
import org.redisson.config.Config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RedisBinaryPayloadTest {

    private final Codec codec;

    RedisBinaryPayloadTest() {
        Config config = new Config();
        new RedisAutoConfiguration().redissonCustomizer(new RedissonProperties()).customize(config);
        codec = config.getCodec();
    }

    @Test
    void readsExistingResponseWithoutChangingItsEncoding() throws IOException {
        ApiResponse<byte[]> response = ApiResponse.success(new byte[]{1, 2, 3});
        response.setTimestamp(123L);
        ByteBuf data = codec.getValueEncoder().encode(response);
        try {
            // 原有编码中 data 已携带 byte[] 的类型标识，普通字符串没有这个标识。
            assertEquals("{\"@class\":\"com.a02.boot.framework.common.domain.ApiResponse\","
                    + "\"code\":200,\"data\":[\"[B\",\"AQID\"],\"message\":\"操作成功\",\"timestamp\":123}",
                    data.toString(StandardCharsets.UTF_8));
            ApiResponse<?> decoded = assertInstanceOf(ApiResponse.class, codec.getValueDecoder().decode(data, null));
            assertArrayEquals(response.getData(), assertInstanceOf(byte[].class, decoded.getData()));
        } finally {
            data.release();
        }
    }

    @Test
    void distinguishesBinaryAndTextWithinAHashValue() throws IOException {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("bytes", new byte[]{1, 2, 3});
        fields.put("text", "AQID");
        fields.put("empty", new byte[0]);
        ByteBuf data = codec.getMapValueEncoder().encode(fields);
        try {
            Map<?, ?> result = assertInstanceOf(Map.class, codec.getMapValueDecoder().decode(data, null));
            assertArrayEquals(new byte[]{1, 2, 3}, assertInstanceOf(byte[].class, result.get("bytes")));
            assertEquals("AQID", result.get("text"));
            assertArrayEquals(new byte[0], assertInstanceOf(byte[].class, result.get("empty")));
        } finally {
            data.release();
        }
    }

    @Test
    void stillRejectsOtherArrayTypes() throws IOException {
        assertRejected(new int[]{1, 2, 3});
        assertRejected(new Byte[]{1, 2, 3});
        assertRejected(new byte[][]{{1, 2, 3}});
    }

    private void assertRejected(Object value) throws IOException {
        ByteBuf data = codec.getValueEncoder().encode(ApiResponse.success(value));
        try {
            InvalidTypeIdException error = assertThrows(InvalidTypeIdException.class,
                    () -> codec.getValueDecoder().decode(data, null));
            assertEquals(value.getClass().getName(), error.getTypeId());
        } finally {
            data.release();
        }
    }
}
