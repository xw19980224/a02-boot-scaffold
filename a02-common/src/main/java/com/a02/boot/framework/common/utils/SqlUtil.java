package com.a02.boot.framework.common.utils;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;

import java.util.regex.Pattern;

/**
 * sql操作工具类
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class SqlUtil {

    /**
     * 单个排序片段正则：合法标识符（可选 table. 前缀）及可选的 asc/desc 方向
     */
    public static final String SQL_PATTERN =
            "^[a-zA-Z_][a-zA-Z0-9_]*(?:\\.[a-zA-Z_][a-zA-Z0-9_]*)?(?:\\s+(?:asc|desc))?$";

    private static final Pattern ORDER_BY_ITEM_PATTERN =
            Pattern.compile(SQL_PATTERN, Pattern.CASE_INSENSITIVE);

    /**
     * 检查字符，防止注入绕过
     */
    public static String escapeOrderBySql(String value) {
        if (StringUtils.isNotEmpty(value) && !isValidOrderBySql(value)) {
            throw new IllegalArgumentException("参数不符合规范，不能进行查询");
        }
        return value;
    }

    /**
     * 验证 order by 语法是否符合规范（按逗号拆分后逐段校验）
     */
    public static boolean isValidOrderBySql(String value) {
        if (StringUtils.isBlank(value)) {
            return false;
        }
        String[] items = value.split(",", -1);
        for (String item : items) {
            String trimmed = item.trim();
            if (trimmed.isEmpty() || !ORDER_BY_ITEM_PATTERN.matcher(trimmed).matches()) {
                return false;
            }
        }
        return true;
    }
}
