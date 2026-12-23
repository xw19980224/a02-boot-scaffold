package com.a02.boot.framework.common.utils;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GsonUtilDateReadTest {

    private record NewOrder(LocalDateTime createdAt) {}
    private record LegacyOrder(Date createdAt) {}

    @Test
    void readsTheTimeWrittenByTheOtherOrderModel() {
        LocalDateTime time = LocalDateTime.of(2026, 3, 14, 17, 11, 30);
        String json = GsonUtil.toJson(new NewOrder(time));

        assertEquals("{\"createdAt\":\"2026-03-14 17:11:30\"}", json);
        assertEquals(Date.from(time.atZone(ZoneId.systemDefault()).toInstant()),
                GsonUtil.fromJson(json, LegacyOrder.class).createdAt());
    }

    @Test
    void keepsTheOriginalDateOutputAndReadsPreviouslyStoredValues() {
        Date when = Date.from(Instant.parse("2026-03-14T17:11:30Z"));
        LegacyOrder order = new LegacyOrder(when);
        String stored = new Gson().toJson(order);

        assertEquals(stored, GsonUtil.toJson(order));
        assertEquals(order, GsonUtil.fromJson(stored, LegacyOrder.class));
        assertNull(GsonUtil.fromJson("null", Date.class));
    }

    @Test
    void preservesOffsetsAndMillisecondsInMixedInput() {
        String input = "[\"2024-02-29 08:10:00\",\"2026-03-15T01:11:30.123+08:00\"]";
        List<Date> dates = GsonUtil.fromJson(input, new TypeToken<List<Date>>() {});

        assertEquals(List.of(
                Date.from(LocalDateTime.of(2024, 2, 29, 8, 10).atZone(ZoneId.systemDefault()).toInstant()),
                Date.from(Instant.parse("2026-03-14T17:11:30.123Z"))), dates);
    }

    @Test
    void rejectsCalendarCorrections() {
        for (String value : List.of("2025-02-29 10:00:00", "2026-04-31 10:00:00", "2026-12-31 24:00:00")) {
            assertThrows(JsonParseException.class, () -> GsonUtil.fromJson(GsonUtil.toJson(value), Date.class));
        }
    }
}
