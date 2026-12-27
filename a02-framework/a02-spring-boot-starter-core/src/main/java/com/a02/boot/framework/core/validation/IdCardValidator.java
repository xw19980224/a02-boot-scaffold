package com.a02.boot.framework.core.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/**
 * 身份证号校验器
 */
public class IdCardValidator implements ConstraintValidator<IdCard, String> {

    /**
     * 18位身份证校验码加权因子
     */
    private static final int[] WEIGHT = {7, 9, 10, 5, 8, 4, 2, 1, 6, 3, 7, 9, 10, 5, 8, 4, 2};

    /**
     * 18位身份证校验码
     */
    private static final char[] CHECK_CODE = {'1', '0', 'X', '9', '8', '7', '6', '5', '4', '3', '2'};

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null || value.isEmpty()) {
            return true;
        }

        int length = value.length();
        if ((length != 15 && length != 18) || value.charAt(0) == '0') {
            return false;
        }

        // 检查数字时同时计算 18 位号码的加权和。
        boolean hasCheckCode = length == 18;
        int digits = hasCheckCode ? 17 : 15;
        int sum = 0;
        for (int i = 0; i < digits; i++) {
            int digit = value.charAt(i) - '0';
            if (digit < 0 || digit > 9) {
                return false;
            }
            if (hasCheckCode) {
                sum += digit * WEIGHT[i];
            }
        }

        if (hasCheckCode) {
            int century = twoDigits(value, 6);
            if (century != 19 && century != 20) {
                return false;
            }
            char check = value.charAt(17);
            if ((check == 'x' ? 'X' : check) != CHECK_CODE[sum % 11]) {
                return false;
            }
        }

        // 15 位用 yyMMdd，18 位用 yyyyMMdd。
        int monthIndex = hasCheckCode ? 10 : 8;
        int month = twoDigits(value, monthIndex);
        int day = twoDigits(value, monthIndex + 2);
        return month >= 1 && month <= 12 && day >= 1 && day <= 31;
    }

    private static int twoDigits(String value, int offset) {
        return (value.charAt(offset) - '0') * 10 + (value.charAt(offset + 1) - '0');
    }
}
