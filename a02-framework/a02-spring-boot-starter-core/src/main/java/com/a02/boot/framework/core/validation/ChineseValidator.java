package com.a02.boot.framework.core.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/**
 * 校验非空字符串是否仅包含当前 JDK 识别的汉字（含扩展区汉字和〇）。
 * {@code null} 和空串通过校验，必填字段请配合 {@code @NotBlank} 使用。
 */
public class ChineseValidator implements ConstraintValidator<Chinese, String> {

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null || value.isEmpty()) {
            return true;
        }
        // 按码点检查扩展区汉字，排除部首、重复符号和其他文字的表意字符。
        for (int i = 0; i < value.length(); ) {
            int cp = value.codePointAt(i);
            if (!Character.isIdeographic(cp) || Character.UnicodeScript.of(cp) != Character.UnicodeScript.HAN) {
                return false;
            }
            i += Character.charCount(cp);
        }
        return true;
    }
}
