package com.a02.boot.framework.core.validation;

import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * TODO
 */
public class ChineseValidatorTest {
    private final ChineseValidator validator = new ChineseValidator();

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"中文", "一龥", "王䶮", "𠮷野", "二〇二六"})
    void acceptsHanIdeographsAndKeepsOptionalValues(String value) {
        assertTrue(validator.isValid(value, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"𠮷A", "张 A", "张3", "张，三", "张\n三", "张🙂", "あ", "々", "⼀", "𗀀", "\uD842", "\uDFB7"})
    void rejectsOtherScriptsSymbolsAndUnpairedSurrogates(String value) {
        assertFalse(validator.isValid(value, null));
    }

    @Test
    void validatesAnAnnotatedField() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var beanValidator = factory.getValidator();
            assertTrue(beanValidator.validateValue(Entry.class, "name", "王䶮𠮷").isEmpty());
            assertFalse(beanValidator.validateValue(Entry.class, "name", "王A").isEmpty());
        }
    }

    private static class Entry {
        @Chinese
        String name;
    }
}
