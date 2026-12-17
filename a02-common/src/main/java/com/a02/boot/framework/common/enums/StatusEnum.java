package com.a02.boot.framework.common.enums;

import com.google.gson.annotations.SerializedName;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 状态枚举
 */
@Getter
@AllArgsConstructor
public enum StatusEnum implements BasicEnum<Integer, StatusEnum> {

    // Gson 仍写入枚举名，读取时也接受 Jackson 按 BasicEnum.getCode() 输出的状态码。
    @SerializedName(value = "DISABLE", alternate = "0")
    DISABLE(0, "禁用"),

    @SerializedName(value = "ENABLE", alternate = "1")
    ENABLE(1, "启用");

    private final Integer code;
    private final String desc;
}
