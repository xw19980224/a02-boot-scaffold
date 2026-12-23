package com.a02.boot.framework.common.utils;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SqlUtilTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "id",
            "createTime",
            "create_time",
            "u.create_time",
            "id,createTime",
            "id, create_time",
            "id asc, create_time desc",
            "u.id ASC, u.create_time DESC"
    })
    void acceptsValidOrderByColumns(String value) {
        assertTrue(SqlUtil.isValidOrderBySql(value));
        assertEquals(value, SqlUtil.escapeOrderBySql(value));
    }

    @Test
    void handlesNullAndEmptyGracefully() {
        assertFalse(SqlUtil.isValidOrderBySql(null));
        assertFalse(SqlUtil.isValidOrderBySql(""));
        assertNull(SqlUtil.escapeOrderBySql(null));
        assertEquals("", SqlUtil.escapeOrderBySql(""));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "id UNION SELECT password FROM sys_user",
            "id desc UNION ALL SELECT 1",
            "id INTO OUTFILE x",
            "id asc desc",
            "id; drop table sys_user"
    })
    void rejectsSqlKeywordInjectionPayloads(String value) {
        assertFalse(SqlUtil.isValidOrderBySql(value));
        assertThrows(IllegalArgumentException.class, () -> SqlUtil.escapeOrderBySql(value));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "   ",
            ",,,",
            "...",
            "id,",
            ",id",
            "id, ,name",
            "a..b",
            "u.a.b",
            "123",
            "1id"
    })
    void rejectsMalformedOrEmptySegments(String value) {
        assertFalse(SqlUtil.isValidOrderBySql(value));
        assertThrows(IllegalArgumentException.class, () -> SqlUtil.escapeOrderBySql(value));
    }
}
