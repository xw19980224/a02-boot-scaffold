package com.a02.boot.framework.common.utils;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GsonUtilLocalDateTimeTest {

    @Test
    void preservesSecondPrecisionAndNullsInOrderExports() {
        LocalDateTime time = LocalDateTime.of(2024, 2, 29, 3, 4, 5, 999_999_999);
        LocalDateTime[] values = {null, time};

        assertEquals("[null,\"2024-02-29 03:04:05\"]", GsonUtil.toJson(values));
        assertEquals("[\n  null,\n  \"2024-02-29 03:04:05\"\n]", GsonUtil.toJsonPretty(values));
        assertEquals(time.withNano(0), GsonUtil.fromJson(GsonUtil.toJson(time), LocalDateTime.class));
    }

    @Test
    void matchesTheFormatterForEveryYearOnTheFastPath() {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        for (int year = 1; year <= 9999; year++) {
            LocalDateTime time = LocalDateTime.of(year, year % 12 + 1, year % 28 + 1,
                    year % 24, year % 60, (year / 60) % 60, 123_456_789);
            assertEquals("\"" + formatter.format(time) + "\"", GsonUtil.toJson(time));
        }
    }

    @Test
    void keepsExtendedYearFormattingBeyondFourDigits() {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        for (int year : new int[]{9999, 10000, 999_999_999}) {
            LocalDateTime time = LocalDateTime.of(year, 12, 31, 23, 59, 59);
            String expected = "\"" + formatter.format(time) + "\"";
            assertEquals(expected, GsonUtil.toJson(time));
            assertEquals(expected, GsonUtil.toJsonPretty(time));
        }
    }
}
