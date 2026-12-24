package com.a02.boot.framework.common.utils;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FormatDecimalBytesTest {
    @ParameterizedTest
    @CsvSource({
            "0, 0 B", "999, 999 B", "1000, 1.00 kB", "1005, 1.01 kB",
            "999994, 999.99 kB", "999995, 1.00 MB", "1000000, 1.00 MB",
            "1000000000, 1.00 GB", "1000000000000, 1.00 TB",
            "1000000000000000, 1.00 PB", "999994999999999999, 999.99 PB",
            "999995000000000000, 1.00 EB", "9223372036854775807, 9.22 EB"
    })
    void roundsOnceAndPromotesAtTheBoundary(long bytes, String expected) {
        assertEquals(expected, FormatUtils.formatDecimalBytes(bytes));
    }

    @Test
    void rejectsNegativeCapacity() {
        assertThrows(IllegalArgumentException.class, () -> FormatUtils.formatDecimalBytes(-1));
    }

    @Test
    void leavesTheOriginalBinaryThresholdAlone() {
        assertEquals("1000 B", FormatUtils.formatBytes(1000));
        assertEquals("1.00 kB", FormatUtils.formatDecimalBytes(1000));
    }
}
