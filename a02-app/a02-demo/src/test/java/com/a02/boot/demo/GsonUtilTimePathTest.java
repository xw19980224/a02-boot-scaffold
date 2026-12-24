package com.a02.boot.demo;

import com.a02.boot.framework.common.utils.GsonUtil;
import com.google.gson.reflect.TypeToken;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GsonUtilTimePathTest {
    record Order(LocalDateTime paidAt) {}
    record Batch(List<Order> orders) {}

    @Test
    void namesTheBrokenFieldWithoutEchoingItsValue() {
        String json = """
                {"orders":[{"paidAt":"2026-12-01 10:00:00"},{"paidAt":"bad-value"}]}
                """;
        var error = assertThrows(DateTimeParseException.class, () -> GsonUtil.fromJson(json, Batch.class));
        assertTrue(error.getMessage().contains("$.orders[1].paidAt"), error::getMessage);
        assertFalse(error.getMessage().contains("bad-value"));
        assertEquals("bad-value", error.getParsedString());
        assertEquals(0, error.getErrorIndex());
        assertInstanceOf(DateTimeParseException.class, error.getCause());
    }

    @Test
    void reportsConsumedArrayIndexRatherThanNextIndex() {
        var type = new TypeToken<List<LocalDateTime>>() {};
        var error = assertThrows(DateTimeParseException.class,
                () -> GsonUtil.fromJson("[null,\"2026-13-01 00:00:00\"]", type));
        assertTrue(error.getMessage().contains("$[1]"), error::getMessage);
    }

    @Test
    void keepsExistingSingleElementCoercion() {
        var order = GsonUtil.fromJson("{\"paidAt\":[\"2026-12-01 10:00:00\"]}", Order.class);
        assertEquals(LocalDateTime.of(2026, 12, 1, 10, 0), order.paidAt());
    }

    @Test
    void keepsTimeFormatAndNullHandling() {
        var order = new Order(LocalDateTime.of(2024, 2, 29, 10, 0));
        assertEquals("{\"paidAt\":\"2024-02-29 10:00:00\"}", GsonUtil.toJson(order));
        assertEquals(order, GsonUtil.fromJson(GsonUtil.toJsonPretty(order), Order.class));
        assertEquals("{}", GsonUtil.toJson(new Order(null)));
        assertNull(GsonUtil.fromJson("null", LocalDateTime.class));
    }
}
