package com.a02.boot.framework.crypto.web;

import com.a02.boot.framework.crypto.annotation.ApiCrypto;
import org.springframework.core.MethodParameter;
import org.springframework.core.annotation.AnnotatedElementUtils;

import java.lang.reflect.Method;

/**
 * 解析方法或控制器类上的 {@link ApiCrypto} 注解（方法级优先于类级）。
 */
final class CryptoAnnotationResolver {

    private CryptoAnnotationResolver() {
    }

    static ApiCrypto resolve(MethodParameter parameter) {
        if (parameter == null) {
            return null;
        }
        Method method = parameter.getMethod();
        if (method != null) {
            ApiCrypto onMethod = AnnotatedElementUtils.findMergedAnnotation(method, ApiCrypto.class);
            if (onMethod != null) {
                return onMethod;
            }
        }
        return AnnotatedElementUtils.findMergedAnnotation(parameter.getContainingClass(), ApiCrypto.class);
    }
}
