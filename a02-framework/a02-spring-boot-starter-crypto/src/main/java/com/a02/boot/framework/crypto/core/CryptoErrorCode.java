package com.a02.boot.framework.crypto.core;

import com.a02.boot.framework.common.enums.ResponseEnum;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 加解密异常分类码。
 *
 * <p>严格区分客户端输入/重放/密文篡改错误（400）与服务端密钥配置/加密异常（500），
 * 对外仅返回脱敏后的 {@code clientMessage}，避免向客户端泄露填充或认证标签细节。</p>
 */
@Getter
@AllArgsConstructor
public enum CryptoErrorCode {

    /** 加密信封格式缺失、算法不匹配或字段非法 */
    INVALID_PAYLOAD(ResponseEnum.BAD_REQUEST.getCode(), "加密请求格式无效"),

    /** 请求体超过允许的最大字节数 */
    PAYLOAD_TOO_LARGE(ResponseEnum.BAD_REQUEST.getCode(), "请求体大小超出限制"),

    /** 未知密钥标识 */
    UNKNOWN_KEY_ID(ResponseEnum.BAD_REQUEST.getCode(), "不支持的密钥标识"),

    /** 请求时间戳缺失或超出允许的时间窗口 */
    TIMESTAMP_EXPIRED(ResponseEnum.BAD_REQUEST.getCode(), "请求已过期或时间戳无效"),

    /** 检测到重复 nonce（疑似重放攻击） */
    REPLAY_DETECTED(ResponseEnum.BAD_REQUEST.getCode(), "请求已被重复提交"),

    /** 密文解密失败或 GCM 认证标签校验不通过 */
    DECRYPT_FAILED(ResponseEnum.BAD_REQUEST.getCode(), "请求解密失败"),

    /** 服务端密钥未配置、格式错误或密钥强度不达标 */
    KEY_CONFIG_ERROR(ResponseEnum.INTERNAL_SERVER_ERROR.getCode(), "服务加密配置异常"),

    /** 服务端响应加密执行失败 */
    ENCRYPT_FAILED(ResponseEnum.INTERNAL_SERVER_ERROR.getCode(), "响应加密失败");

    /** 对应的业务返回码（沿用 {@link ResponseEnum} 语义） */
    private final int code;

    /** 可安全返回给调用方的脱敏提示文案 */
    private final String clientMessage;
}
