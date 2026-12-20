package com.a02.boot.framework.sa.helper;

import cn.dev33.satoken.stp.StpLogic;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class LoginHelperLoginIdTest {

    @ParameterizedTest
    @MethodSource("validIds")
    void preservesIdsThatFitExactlyInALong(Object loginId, long expected) {
        assertEquals(expected, LoginHelper.getLoginId(new FixedLoginLogic(true, loginId)));
    }

    static Stream<Arguments> validIds() {
        return Stream.of(
                Arguments.of(42L, 42L),
                Arguments.of(42, 42L),
                Arguments.of((short) 42, 42L),
                Arguments.of((byte) 42, 42L),
                Arguments.of("42", 42L),
                Arguments.of(Long.MIN_VALUE, Long.MIN_VALUE),
                Arguments.of(Long.MAX_VALUE, Long.MAX_VALUE),
                Arguments.of(new BigInteger("9223372036854775807"), Long.MAX_VALUE),
                Arguments.of(new BigDecimal("42.00"), 42L),
                Arguments.of(new BigDecimal("1E+3"), 1000L),
                Arguments.of(42.0d, 42L),
                Arguments.of(42.0f, 42L),
                Arguments.of((double) Long.MIN_VALUE, Long.MIN_VALUE),
                Arguments.of(new AtomicLong(42L), 42L));
    }

    @ParameterizedTest
    @MethodSource("invalidIds")
    void doesNotReturnAnotherIdForFractionalOrOutOfRangeNumbers(Object loginId) {
        assertNull(LoginHelper.getLoginId(new FixedLoginLogic(true, loginId)));
    }

    static Stream<Object> invalidIds() {
        return Stream.of(
                new BigInteger("9223372036854775808"),
                new BigInteger("-9223372036854775809"),
                new BigInteger("18446744073709551617"),
                new BigDecimal("9223372036854775808"),
                new BigDecimal("1.9"),
                new BigDecimal("-1.9"),
                1.5d,
                Float.NaN,
                Double.NaN,
                Double.POSITIVE_INFINITY,
                Double.NEGATIVE_INFINITY,
                Double.MAX_VALUE,
                (double) Long.MAX_VALUE,
                "9223372036854775808",
                "1.5",
                "user-42");
    }

    @Test
    void returnsNullWhenNotLoggedInWithoutReadingAnId() {
        assertNull(LoginHelper.getLoginId(new FixedLoginLogic(false, null) {
            @Override
            public Object getLoginId() {
                throw new AssertionError("An anonymous request must not read a login ID");
            }
        }));
    }

    @Test
    void returnsNullWhenTheLoginIdIsNull() {
        assertNull(LoginHelper.getLoginId(new FixedLoginLogic(true, null)));
    }

    private static class FixedLoginLogic extends StpLogic {
        private final boolean loggedIn;
        private final Object loginId;

        FixedLoginLogic(boolean loggedIn, Object loginId) {
            super("login-id-regression");
            this.loggedIn = loggedIn;
            this.loginId = loginId;
        }

        @Override
        public boolean isLogin() {
            return loggedIn;
        }

        @Override
        public Object getLoginId() {
            return loginId;
        }
    }
}
