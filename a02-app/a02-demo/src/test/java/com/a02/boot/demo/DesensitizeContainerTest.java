package com.a02.boot.demo;

import com.a02.boot.framework.web.desensitize.annotation.Desensitize;
import com.a02.boot.framework.web.desensitize.enums.DesensitizeType;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DesensitizeContainerTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void masksOnlyTheAnnotatedListAndKeepsPositionsAndDuplicates() throws Exception {
        record Batch(@Desensitize(type = DesensitizeType.PHONE) List<String> phones,
                     List<String> labels,
                     @Desensitize(type = DesensitizeType.EMAIL) List<String> emails) {}

        var phones = Arrays.asList("13800138000", null, "13900139000", "13800138000");
        var batch = new Batch(phones, List.of("12345678901"), List.of("alice@example.com"));
        var json = mapper.readTree(mapper.writeValueAsString(batch));

        assertEquals(mapper.readTree("""
                {
                  "phones": ["138****8000", null, "139****9000", "138****8000"],
                  "labels": ["12345678901"],
                  "emails": ["a***@example.com"]
                }
                """), json);
        assertEquals("13800138000", phones.get(0));
    }

    @Test
    void appliesCustomOptionsToArrayElements() throws Exception {
        record Shipping(@Desensitize(type = DesensitizeType.CUSTOM, prefixLength = 1,
                suffixLength = 2, maskChar = "#") String[] codes) {}

        var input = new Shipping(new String[]{"A12345", null});
        assertEquals(mapper.readTree("""
                {"codes":["A###45",null]}
                """), mapper.readTree(mapper.writeValueAsString(input)));
        assertEquals("A12345", input.codes()[0]);
    }

    @Test
    void masksOnlyMapValues() throws Exception {
        record Shipping(@Desensitize(type = DesensitizeType.NAME) Map<String, String> recipients) {}

        var input = new Shipping(Map.of("order-1", "张小明"));
        assertEquals(mapper.readTree("""
                {"recipients":{"order-1":"张*明"}}
                """), mapper.readTree(mapper.writeValueAsString(input)));
    }

    @Test
    void keepsJacksonInChargeOfEmptyAndNullContainers() throws Exception {
        record Batch(@Desensitize(type = DesensitizeType.PHONE) List<String> phones,
                     @Desensitize(type = DesensitizeType.EMAIL) String[] emails) {}

        var batch = new Batch(List.of(), null);
        assertEquals(mapper.readTree("""
                {"phones":[],"emails":null}
                """), mapper.readTree(mapper.writeValueAsString(batch)));
        var nonEmpty = new ObjectMapper();
        nonEmpty.setDefaultPropertyInclusion(JsonInclude.Include.NON_EMPTY);
        assertEquals("{}", nonEmpty.writeValueAsString(batch));
    }

    @Test
    void doesNotSilentlyWriteUnsupportedNestedValues() {
        record Nested(@Desensitize(type = DesensitizeType.PHONE) List<List<String>> groups) {}

        assertThrows(JsonMappingException.class,
                () -> mapper.writeValueAsString(new Nested(List.of(List.of("13800138000")))));
    }
}
