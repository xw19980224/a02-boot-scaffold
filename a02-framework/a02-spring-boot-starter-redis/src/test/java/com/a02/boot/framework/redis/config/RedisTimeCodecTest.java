package com.a02.boot.framework.redis.config;

import com.a02.boot.framework.redis.config.properties.RedissonProperties;
import com.fasterxml.jackson.annotation.JsonFormat;
import io.netty.buffer.ByteBuf;
import org.junit.jupiter.api.Test;
import org.redisson.client.codec.Codec;
import org.redisson.client.handler.State;
import org.redisson.client.protocol.Decoder;
import org.redisson.client.protocol.Encoder;
import org.redisson.config.Config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashSet;
import java.util.Set;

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

    @Test
    void directValuesKeepTheirTypesAndDoNotCollideWithStrings() throws IOException {
        var slot = ZonedDateTime.parse("2026-11-01T01:30-05:00[America/New_York]");
        var offset = slot.toOffsetDateTime();
        var inputs = Set.of(slot, offset, slot.toString(), offset.toString());
        var payloads = new HashSet<String>();
        for (Object value : inputs) {
            ByteBuf buf = codec.getValueEncoder().encode(value);
            try {
                payloads.add(buf.toString(StandardCharsets.UTF_8));
                assertEquals(value, codec.getValueDecoder().decode(buf, new State()));
            } finally {
                buf.release();
            }
        }
        assertEquals(inputs.size(), payloads.size());
    }

    @Test
    void hashValuesPreserveTimeTypes() throws IOException {
        var time = OffsetDateTime.parse("2026-05-01T00:15:00.123456789+05:45");
        var slot = time.atZoneSameInstant(ZoneId.of("Asia/Kathmandu"));
        for (Object value : new Object[]{time, slot, time.toString(), slot.toString()}) {
            assertEquals(value, roundTrip(value, codec.getMapValueEncoder(), codec.getMapValueDecoder()));
        }
    }

    @Test
    void presentationPatternsCannotDiscardCachePrecisionOrZone() throws IOException {
        DisplayBooking item = new DisplayBooking();
        item.slot = ZonedDateTime.parse("2026-11-01T01:30:09.123456789-05:00[America/New_York]");
        item.offset = item.slot.toOffsetDateTime();
        item.dynamic = item.slot;
        var copy = (DisplayBooking) roundTrip(item, codec.getValueEncoder(), codec.getValueDecoder());
        assertEquals(item.slot, copy.slot);
        assertEquals(item.offset, copy.offset);
        assertEquals(item.dynamic, copy.dynamic);
    }

    private Object roundTrip(Object value, Encoder encoder, Decoder<?> decoder) throws IOException {
        ByteBuf bytes = encoder.encode(value);
        try {
            return decoder.decode(bytes, new State());
        } finally {
            bytes.release();
        }
    }

    static class DisplayBooking {
        @JsonFormat(pattern = "uuuu/MM/dd HH:mm")
        public ZonedDateTime slot;
        @JsonFormat(pattern = "uuuu/MM/dd HH:mm XXX")
        public OffsetDateTime offset;
        public Object dynamic;
    }

    static class Booking {
        public OffsetDateTime storeTime;
        public OffsetDateTime utcTime;
        public ZonedDateTime slot;
        public LocalDateTime createdAt;
    }
}
