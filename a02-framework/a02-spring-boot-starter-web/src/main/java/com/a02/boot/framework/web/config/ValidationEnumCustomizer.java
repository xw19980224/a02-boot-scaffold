package com.a02.boot.framework.web.config;

import com.a02.boot.framework.common.enums.BasicEnum;
import com.a02.boot.framework.core.validation.Flag;
import com.a02.boot.framework.core.validation.InEnum;
import com.fasterxml.jackson.databind.JavaType;
import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.oas.models.media.Schema;
import jakarta.validation.groups.Default;
import org.springdoc.core.customizers.PropertyCustomizer;
import org.springframework.util.ClassUtils;

import java.lang.annotation.Annotation;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;

/** 将简单字段上的枚举校验同步到 SpringDoc，保留枚举声明顺序和 JSON 值类型。 */
final class ValidationEnumCustomizer implements PropertyCustomizer {

    @Override
    @SuppressWarnings({"rawtypes", "unchecked"})
    public Schema customize(Schema property, AnnotatedType type) {
        if (property == null || property.getEnum() != null || property.get$ref() != null
                || Boolean.TRUE.equals(property.getNullable()) || type.getCtxAnnotations() == null) {
            return property;
        }
        Class<?> field = scalarType(type, property);
        if (field == null) {
            return property;
        }

        Set<?> values = null;
        for (Annotation annotation : type.getCtxAnnotations()) {
            Set<?> allowed;
            if (annotation instanceof InEnum inEnum && appliesToDefault(inEnum.groups())) {
                allowed = enumCodes(inEnum, field);
            } else if (annotation instanceof Flag flag && field == Integer.class && appliesToDefault(flag.groups())) {
                allowed = integerFlags(flag);
            } else {
                continue;
            }
            if (values == null) {
                values = allowed;
            } else {
                values.retainAll(allowed);
            }
        }
        if (values != null && !values.isEmpty()) {
            property.setEnum(new ArrayList<>(values));
        }
        return property;
    }

    private static boolean appliesToDefault(Class<?>[] groups) {
        return groups.length == 0 || Arrays.asList(groups).contains(Default.class);
    }

    private static Class<?> scalarType(AnnotatedType type, Schema<?> property) {
        Class<?> raw = type.getType() instanceof JavaType javaType ? javaType.getRawClass()
                : type.getType() instanceof Class<?> clazz ? clazz : null;
        if (raw == null) {
            return null;
        }
        Class<?> field = ClassUtils.resolvePrimitiveIfNecessary(raw);
        if (field != Integer.class && field != Long.class && field != String.class) {
            return null;
        }
        // OpenAPI 3.0 用 type，3.1 用 types。保留可空或多类型声明。
        String kind = field == String.class ? "string" : "integer";
        boolean matches = property.getTypes() == null ? kind.equals(property.getType())
                : Set.of(kind).equals(property.getTypes());
        return matches ? field : null;
    }

    private static Set<Object> enumCodes(InEnum annotation, Class<?> field) {
        Set<Object> codes = new LinkedHashSet<>();
        BasicEnum<?, ?>[] constants = annotation.value().getEnumConstants();
        if (constants != null) {
            for (BasicEnum<?, ?> constant : constants) {
                Object code = constant.getCode();
                if (field.isInstance(code)) {
                    codes.add(code);
                }
            }
        }
        return codes;
    }

    private static Set<Integer> integerFlags(Flag flag) {
        Set<Integer> result = new LinkedHashSet<>();
        for (String text : flag.value()) {
            try {
                Integer value = Integer.valueOf(text);
                // FlagValidator 按十进制字符串精确比较，"01" 不能作为 1 的别名。
                if (value.toString().equals(text)) {
                    result.add(value);
                }
            } catch (NumberFormatException ignored) {
                // 非整数或越界文本无法与 Integer 匹配。
            }
        }
        return result;
    }
}
