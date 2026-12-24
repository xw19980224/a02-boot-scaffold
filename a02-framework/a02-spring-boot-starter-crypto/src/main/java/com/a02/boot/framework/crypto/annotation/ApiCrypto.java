package com.a02.boot.framework.crypto.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 声明接口或控制器启用 HYBRID_GCM 请求解密与响应加密。
 *
 * <p>可标注在 Controller 类或具体处理方法上；方法级注解优先于类级注解，
 * 可用于在启用加密的控制器内对个别接口关闭解密或加密。</p>
 */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface ApiCrypto {

    /**
     * 是否对请求体执行 HYBRID_GCM 解密。
     */
    boolean decryptRequest() default true;

    /**
     * 是否对响应体执行 HYBRID_GCM 加密。
     */
    boolean encryptResponse() default true;

    /**
     * 当请求体不是加密信封时，是否允许明文透传（默认关闭，防止降级攻击）。
     *
     * <p>全局开关 {@code a02.crypto.allow-plaintext-request=true} 同样生效；
     * 若请求体本身声明了 {@code alg=HYBRID_GCM}，则仍强制校验与解密，不会降级为明文。</p>
     */
    boolean allowPlaintextRequest() default false;

    /**
     * 指定响应加密使用的客户端公钥标识（keyId）。
     *
     * <p>留空时依次尝试从请求头（默认 {@code X-Crypto-Client-Key-Id}）和默认客户端公钥解析。</p>
     */
    String keyId() default "";
}
