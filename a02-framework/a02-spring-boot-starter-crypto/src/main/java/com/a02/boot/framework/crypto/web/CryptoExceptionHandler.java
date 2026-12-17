package com.a02.boot.framework.crypto.web;

import com.a02.boot.framework.common.domain.ApiResponse;
import com.a02.boot.framework.crypto.core.CryptoException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 加解密异常统一处理器。
 *
 * <p>优先级高于 {@code GlobalExceptionHandler}（{@code @Order(10)}），确保 {@link CryptoException}
 * 不会被兜底的 {@code RuntimeException} 处理器误吞为 500；对外仅返回脱敏提示，不在响应中泄露 JCA 内部细节。</p>
 */
@Slf4j
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
@RestControllerAdvice
public class CryptoExceptionHandler {

    @ExceptionHandler(CryptoException.class)
    public ApiResponse<Void> handleCryptoException(CryptoException ex) {
        if (ex.isServerError()) {
            log.error("加解密服务端异常 [{}]: {}", ex.getErrorCode(), ex.getMessage(), ex);
        } else {
            log.warn("加解密请求异常 [{}]: {}", ex.getErrorCode(), ex.getMessage());
        }
        return ApiResponse.failed(ex.getCode(), ex.getClientMessage());
    }
}
