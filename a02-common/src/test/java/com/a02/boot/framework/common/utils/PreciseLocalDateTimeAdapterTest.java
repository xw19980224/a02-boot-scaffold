package com.a02.boot.framework.common.utils;

import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;
import com.google.gson.annotations.JsonAdapter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PreciseLocalDateTimeAdapterTest {
    private record Row(@JsonAdapter(PreciseLocalDateTimeAdapter.class) LocalDateTime event,
                       LocalDateTime display) {}

    @ParameterizedTest
    @CsvSource({
            "0,         '2024-02-29 08:30:00'",
            "1,         '2024-02-29 08:30:00.000000001'",
            "2,         '2024-02-29 08:30:00.000000002'",
            "100000000, '2024-02-29 08:30:00.1'",
            "120000000, '2024-02-29 08:30:00.12'",
            "999999999, '2024-02-29 08:30:00.999999999'"
    })
    void keepsOnlyTheAnnotatedFieldPrecise(int nanos, String expected) {
        var base = LocalDateTime.of(2024, 2, 29, 8, 30);
        var time = base.withNano(nanos);
        var row = new Row(time, time);
        for (var json : new String[]{GsonUtil.toJson(row), GsonUtil.toJsonPretty(row)}) {
            var object = JsonParser.parseString(json).getAsJsonObject();
            assertEquals(expected, object.get("event").getAsString());
            assertEquals("2024-02-29 08:30:00", object.get("display").getAsString());
            assertEquals(new Row(time, base), GsonUtil.fromJson(json, Row.class));
        }
    }

    @Test
    void honorsNullSafeAndTheExistingNullOmissionPolicy() {
        assertNull(GsonUtil.fromJson("{\"event\":null}", Row.class).event());
        assertEquals("{}", GsonUtil.toJson(new Row(null, null)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"2023-02-29 08:30:00", "2024-02-29 24:00:00", "2024-02-29 08:30:00.",
            "2024-02-29 08:30:00.1234567890", "2024-02-29 08:30:00.001Z"})
    void rejectsInvalidOrZonedTimes(String text) {
        var json = "{\"event\":\"" + text + "\"}";
        assertThrows(JsonSyntaxException.class, () -> GsonUtil.fromJson(json, Row.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"123", "true", "{}", "[\"2024-02-29 08:30:00\"]"})
    void rejectsNonStringTokens(String token) {
        var json = "{\"event\":" + token + "}";
        assertThrows(JsonSyntaxException.class, () -> GsonUtil.fromJson(json, Row.class));
    }
}
