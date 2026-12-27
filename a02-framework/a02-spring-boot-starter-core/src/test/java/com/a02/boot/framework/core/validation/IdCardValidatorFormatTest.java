package com.a02.boot.framework.core.validation;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IdCardValidatorFormatTest {
    private final IdCardValidator validator = new IdCardValidator();

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            "990000000101001", "990000991231001",
            "990000190001010016", "990000209912310017",
            "99000020000229001X", "99000020000229001x"
    })
    void acceptsOptionalValuesAndBothFormats(String value) {
        assertTrue(validator.isValid(value, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "99000000010100", "9900000001010010", "99000020000229001",
            "000000000101001", "99000000０101001", "99000020000229A01X",
            "990000000001001", "990000001301001", "990000000100001", "990000000132001",
            "990000200002290010", "99000020000229001Y"
    })
    void rejectsInvalidLengthsDigitsDatesAndCheckCodes(String value) {
        assertFalse(validator.isValid(value, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "000000200101010010", "990000189912310011", "990000210001010011",
            "990000200000150013", "99000020001301001X", "990000200012000012", "990000200012320016"
    })
    void rejectsInvalidFieldsEvenWhenTheCheckCodeMatches(String value) {
        assertFalse(validator.isValid(value, null));
    }
}
