package com.a02.boot.framework.common.enums;


import com.fasterxml.jackson.annotation.JsonValue;

import java.io.Serializable;
import java.util.Arrays;
import java.util.Objects;

/**
 * 通用枚举接口
 *
 * @param <V> 枚举值的类型
 * @param <E> 子枚举类型
 * @author vains
 */
public interface BasicEnum<V extends Serializable, E extends Enum<E>> {

    /**
     * 根据子枚举和子枚举对应的入参值找到对应的枚举类型
     *
     * @param value 子枚举中对应的值
     * @param clazz 枚举声明类型。从常量获取时用 {@link Enum#getDeclaringClass()}，
     *              带独立类体的常量调用 getClass() 得到的是子类
     * @param <B>   {@link BasicEnum} 的子类类型
     * @param <V>   子枚举值的类型
     * @param <E>   子枚举的类型
     * @return 代码匹配的首个枚举常量，未匹配时返回 null
     * @throws NullPointerException {@code clazz} 为 null 或无法获取该类型的枚举常量
     */
    static <B extends BasicEnum<V, E>, V extends Serializable, E extends Enum<E>> B fromValue(V value, Class<B> clazz) {
        B[] constants = clazz.getEnumConstants();
        if (constants == null) {
            Class<?> parent = clazz.getSuperclass();
            String hint = parent != null && parent.isEnum()
                    ? ". Use getDeclaringClass() instead of getClass() on the enum constant."
                    : "";
            throw new NullPointerException("Cannot read enum constants for " + clazz.getName() + hint);
        }
        return Arrays.stream(constants)
                .filter(e -> Objects.equals(e.getCode(), value))
                .findFirst().orElse(null);
    }

    @JsonValue
    V getCode();

}
