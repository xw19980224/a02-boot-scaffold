package com.a02.boot.framework.redis.config;

import com.a02.boot.framework.redis.config.properties.RedissonProperties;
import io.netty.buffer.ByteBuf;
import org.junit.jupiter.api.Test;
import org.redisson.client.codec.Codec;
import org.redisson.client.handler.State;
import org.redisson.config.Config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import static org.junit.jupiter.api.Assertions.*;

class RedisTimeCodecTest {

    private final Codec codec;

    RedisTimeCodecTest() {
        Config config = new Config();
        new RedisAutoConfiguration().redissonCustomizer(new RedissonProperties()).customize(config);
        codec = config.getCodec();
    }

    @Test
    void keepsOriginalOffsetsEvenForTheSameInstant() throws IOException {
        Booking booking = new Booking();
        booking.storeTime = OffsetDateTime.parse("2026-05-01T00:15:00.123456789+05:45");
        booking.utcTime = OffsetDateTime.parse("2026-04-30T18:30:00.123456789Z");
        assertTrue(booking.storeTime.isEqual(booking.utcTime));

        ByteBuf bytes = codec.getValueEncoder().encode(booking);
        try {
            Booking copy = (Booking) codec.getValueDecoder().decode(bytes, new State());
            assertEquals(booking.storeTime, copy.storeTime);
            assertEquals(booking.utcTime, copy.utcTime);
        } finally {
            bytes.release();
        }
    }

    @Test
    void keepsRegionAndBothOccurrencesOfTheRepeatedHourInHashValues() throws IOException {
        ZonedDateTime first = LocalDateTime.parse("2026-11-01T01:30:00.123456789")
                .atZone(ZoneId.of("America/New_York"));
        ZonedDateTime second = first.withLaterOffsetAtOverlap();
        assertNotEquals(first.toInstant(), second.toInstant());

        Booking booking = new Booking();
        for (ZonedDateTime slot : new ZonedDateTime[]{first, second, first.withZoneSameInstant(ZoneId.of("UTC"))}) {
            booking.slot = slot;
            ByteBuf bytes = codec.getMapValueEncoder().encode(booking);
            try {
                Booking copy = (Booking) codec.getMapValueDecoder().decode(bytes, new State());
                assertEquals(slot, copy.slot);
            } finally {
                bytes.release();
            }
        }
    }

    @Test
    void keepsExistingLocalDateTimeFormatAndNullFields() throws IOException {
        Booking booking = new Booking();
        booking.createdAt = LocalDateTime.of(2026, 1, 2, 3, 4, 5);
        ByteBuf bytes = codec.getValueEncoder().encode(booking);
        try {
            assertTrue(bytes.toString(StandardCharsets.UTF_8).contains("2026-01-02 03:04:05"));
            Booking copy = (Booking) codec.getValueDecoder().decode(bytes, new State());
            assertEquals(booking.createdAt, copy.createdAt);
            assertNull(copy.storeTime);
            assertNull(copy.slot);
        } finally {
            bytes.release();
        }
    }

    static class Booking {
        public OffsetDateTime storeTime;
        public OffsetDateTime utcTime;
        public ZonedDateTime slot;
        public LocalDateTime createdAt;
    }
}
