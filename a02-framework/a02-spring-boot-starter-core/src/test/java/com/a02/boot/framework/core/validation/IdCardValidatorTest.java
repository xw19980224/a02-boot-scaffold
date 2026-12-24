package com.a02.boot.framework.core.validation;

import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link IdCardValidator} 单元测试，覆盖 15/18 位身份证号的格式、公历出生日期与校验码。
 */
public class IdCardValidatorTest {
    private static final int[] WEIGHT = {7, 9, 10, 5, 8, 4, 2, 1, 6, 3, 7, 9, 10, 5, 8, 4, 2};
    private static final char[] CHECK_CODE = {'1', '0', 'X', '9', '8', '7', '6', '5', '4', '3', '2'};

    private final IdCardValidator validator = new IdCardValidator();

    private static String withCheckCode(String body17) {
        int sum = 0;
        for (int i = 0; i < 17; i++) {
            sum += (body17.charAt(i) - '0') * WEIGHT[i];
        }
        return body17 + CHECK_CODE[sum % 11];
    }

    @ParameterizedTest
    @NullAndEmptySource
    void acceptsNullAndEmptyForOptionalFields(String value) {
        assertTrue(validator.isValid(value, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "11010519900101001",
            "11010520000229001",
            "11010520240229001",
            "11010519991231001"
    })
    void acceptsValid18DigitDatesAndBothCheckCodeCases(String body17) {
        String idCard = withCheckCode(body17);
        assertTrue(validator.isValid(idCard, null));
        assertTrue(validator.isValid(idCard.toLowerCase(), null));
    }

    @Test
    void acceptsCheckCodeXUppercaseAndLowercase() {
        // 寻找校验码为 X 的合法 18 位测试号码（非真实个人证件）
        String xId = null;
        for (int seq = 1; seq < 100; seq++) {
            String candidate = withCheckCode(String.format("11010519900101%03d", seq));
            if (candidate.endsWith("X")) {
                xId = candidate;
                break;
            }
        }
        assertTrue(xId != null);
        assertTrue(validator.isValid(xId, null));
        assertTrue(validator.isValid(xId.toLowerCase(), null));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "11010519990230001",
            "11010520230229001",
            "11010519000229001",
            "11010520000431001",
            "11010520000631001",
            "11010520000931001",
            "11010520001131001"
    })
    void rejectsImpossible18DigitDatesEvenWithValidCheckCode(String body17) {
        String idCard = withCheckCode(body17);
        assertFalse(validator.isValid(idCard, null), "应当拒绝非法公历日期: " + idCard);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "110105900101001",
            "110105960229001",
            "110105991231001"
    })
    void acceptsValid15DigitDates(String idCard) {
        assertTrue(validator.isValid(idCard, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "110105990230001",
            "110105990229001",
            "110105000229001",
            "110105990431001"
    })
    void rejectsImpossible15DigitDates(String idCard) {
        assertFalse(validator.isValid(idCard, null), "应当拒绝非法 15 位公历日期: " + idCard);
    }

    @Test
    void rejectsInvalidCheckCodeLengthsAndNonDigits() {
        String valid = withCheckCode("11010519900101001");
        char wrongLast = valid.endsWith("0") ? '1' : '0';
        assertFalse(validator.isValid(valid.substring(0, 17) + wrongLast, null));
        assertFalse(validator.isValid("11010519900101", null));
        assertFalse(validator.isValid("1101051990010100100", null));
        assertFalse(validator.isValid("1101051990010100A1", null));
        assertFalse(validator.isValid("010105199001010011", null));
        assertFalse(validator.isValid("110105199913010011", null));
        assertFalse(validator.isValid("110105199900010011", null));
    }

    @Test
    void validatesAnAnnotatedField() {
        String valid = withCheckCode("11010520240229001");
        String invalidDate = withCheckCode("11010520230229001");
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var beanValidator = factory.getValidator();
            assertTrue(beanValidator.validateValue(Entry.class, "idCard", valid).isEmpty());
            assertFalse(beanValidator.validateValue(Entry.class, "idCard", invalidDate).isEmpty());
        }
    }

    private static class Entry {
        @IdCard
        String idCard;
    }
}
