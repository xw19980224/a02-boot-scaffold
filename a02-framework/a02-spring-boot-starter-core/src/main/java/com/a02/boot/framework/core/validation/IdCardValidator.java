package com.a02.boot.framework.core.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.regex.Pattern;

/**
 * 身份证号校验器
 */
public class IdCardValidator implements ConstraintValidator<IdCard, String> {

    /**
     * 15位身份证正则
     */
    private static final Pattern PATTERN_15 = Pattern.compile("^[1-9]\\d{5}\\d{2}(0[1-9]|1[0-2])(0[1-9]|[12]\\d|3[01])\\d{3}$");

    /**
     * 18位身份证正则
     */
    private static final Pattern PATTERN_18 = Pattern.compile("^[1-9]\\d{5}(19|20)\\d{2}(0[1-9]|1[0-2])(0[1-9]|[12]\\d|3[01])\\d{3}[\\dXx]$");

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

        if (value.length() == 15) {
            if (!PATTERN_15.matcher(value).matches()) {
                return false;
            }
            // 15 位身份证年份固定为 19xx，按真实公历校验（如拒绝 1900-02-29、1999-02-30）
            return isValidBirthDate(
                    1900 + Integer.parseInt(value, 6, 8, 10),
                    Integer.parseInt(value, 8, 10, 10),
                    Integer.parseInt(value, 10, 12, 10)
            );
        }

        if (value.length() == 18) {
            if (!PATTERN_18.matcher(value).matches()) {
                return false;
            }
            boolean validDate = isValidBirthDate(
                    Integer.parseInt(value, 6, 10, 10),
                    Integer.parseInt(value, 10, 12, 10),
                    Integer.parseInt(value, 12, 14, 10)
            );
            // 校验码验证
            return validDate && validateCheckCode(value);
        }

        return false;
    }

    /**
     * 校验出生日期是否为真实存在的公历日期（自动处理大小月与闰年规则）
     */
    private boolean isValidBirthDate(int year, int month, int day) {
        try {
            LocalDate.of(year, month, day);
            return true;
        } catch (DateTimeException e) {
            return false;
        }
    }

    /**
     * 验证18位身份证校验码
     */
    private boolean validateCheckCode(String idCard) {
        int sum = 0;
        for (int i = 0; i < 17; i++) {
            sum += (idCard.charAt(i) - '0') * WEIGHT[i];
        }
        char expectedCheckCode = CHECK_CODE[sum % 11];
        char actualCheckCode = Character.toUpperCase(idCard.charAt(17));
        return expectedCheckCode == actualCheckCode;
    }
}
