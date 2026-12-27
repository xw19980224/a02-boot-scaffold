package com.a02.boot.framework.common.enums;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BasicEnumLookupTest {

    private enum Phase implements BasicEnum<Integer, Phase> {
        DRAFT {
            @Override
            public Integer getCode() {
                return 0;
            }
        },
        SENT;

        @Override
        public Integer getCode() {
            return 1;
        }
    }

    @Test
    void identifiesTheConstantSpecificSubclass() {
        Phase sample = Phase.DRAFT;
        var ex = assertThrows(NullPointerException.class,
                () -> BasicEnum.fromValue(1, sample.getClass()));
        assertTrue(ex.getMessage().contains(sample.getClass().getName()));
        assertTrue(ex.getMessage().contains("getDeclaringClass()"));
    }

    @Test
    void avoidsSuggestingAnEnumMethodOnAnOrdinaryImplementation() {
        class BasicValue implements BasicEnum<Integer, Phase> {
            @Override
            public Integer getCode() {
                return 1;
            }
        }
        var ex = assertThrows(NullPointerException.class,
                () -> BasicEnum.fromValue(1, BasicValue.class));
        assertTrue(ex.getMessage().contains(BasicValue.class.getName()));
        assertFalse(ex.getMessage().contains("getDeclaringClass()"));
    }

    @Test
    void looksUpAllConstantsUsingTheDeclaringClass() {
        assertSame(Phase.SENT, BasicEnum.fromValue(1, Phase.DRAFT.getDeclaringClass()));
        assertSame(Phase.DRAFT, BasicEnum.fromValue(0, Phase.SENT.getDeclaringClass()));
    }

    @Test
    void keepsTheFirstMatchAndReturnsNullForAnUnknownCode() {
        assertSame(ResponseEnum.FAILED, BasicEnum.fromValue(500, ResponseEnum.class));
        assertNull(BasicEnum.fromValue(-1, ResponseEnum.class));
    }
}
