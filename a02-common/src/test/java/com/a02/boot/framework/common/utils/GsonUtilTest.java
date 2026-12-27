package com.a02.boot.framework.common.utils;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class GsonUtilTest {

    @Test
    void minimumDateTimeSurvivesRoundTrip() {
        String json = GsonUtil.toJson(LocalDateTime.MIN);
        assertEquals(LocalDateTime.MIN, GsonUtil.fromJson(json, LocalDateTime.class));
    }

    @Test
    void yearsOnOppositeSidesOfTheEraRemainDistinct() {
        LocalDateTime before = LocalDateTime.of(-1, 1, 1, 0, 0);
        LocalDateTime after = before.withYear(2);
        assertNotEquals(GsonUtil.toJson(after), GsonUtil.toJson(before));
        assertEquals(before, GsonUtil.fromJson(GsonUtil.toJson(before), LocalDateTime.class));
    }

    @Test
    void yearZeroKeepsItsLeapDay() {
        LocalDateTime leapDay = LocalDateTime.of(0, 2, 29, 12, 30);
        String json = GsonUtil.toJsonPretty(leapDay);
        assertEquals("\"0000-02-29 12:30:00\"", json);
        assertEquals(leapDay, GsonUtil.fromJson(json, LocalDateTime.class));
    }

    @Test
    void ordinaryDatesKeepTheirExistingFormatAndSecondPrecision() {
        LocalDateTime value = LocalDateTime.of(2024, 2, 29, 9, 8, 7, 123_000_000);
        String json = GsonUtil.toJson(value);
        assertEquals("\"2024-02-29 09:08:07\"", json);
        assertEquals(value.withNano(0), GsonUtil.fromJson(json, LocalDateTime.class));
    }
}
