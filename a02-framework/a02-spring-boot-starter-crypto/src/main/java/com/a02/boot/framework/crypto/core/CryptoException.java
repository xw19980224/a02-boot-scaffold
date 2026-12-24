package com.a02.boot.framework.crypto.core;

import lombok.Getter;

/**
 * 加解密模块统一运行时异常。
 *
 * <p>{@link #getMessage()} 用于服务端日志诊断，{@link #getClientMessage()} 用于向客户端返回安全提示。</p>
 */
@Getter
public class CryptoException extends RuntimeException {

    private final CryptoErrorCode errorCode;

    public CryptoException(CryptoErrorCode errorCode, String internalMessage) {
        super(internalMessage);
        this.errorCode = errorCode;
    }

    public CryptoException(CryptoErrorCode errorCode, String internalMessage, Throwable cause) {
        super(internalMessage, cause);
        this.errorCode = errorCode;
    }

    /**
     * 返回对应的业务状态码（400 或 500）。
     */
    public int getCode() {
        return errorCode.getCode();
    }

    /**
     * 返回脱敏后的客户端错误提示。
     */
    public String getClientMessage() {
        return errorCode.getClientMessage();
    }

    /**
     * 是否属于服务端内部配置或加密失败（5xx）。
     */
    public boolean isServerError() {
        return errorCode.getCode() >= 500;
    }
}
