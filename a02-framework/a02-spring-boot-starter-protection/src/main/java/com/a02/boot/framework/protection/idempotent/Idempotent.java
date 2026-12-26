package com.a02.boot.framework.protection.idempotent;

import java.lang.annotation.*;
import java.util.concurrent.TimeUnit;

/**
 * 幂等性注解
 * <p>
 * 标注此注解的接口在指定时间内只能执行一次
 * </p>
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Idempotent {

    /**
     * 幂等 Key 前缀
     */
    String prefix() default "idempotent";

    /**
     * 幂等 Key 生成策略
     */
    KeyStrategy keyStrategy() default KeyStrategy.PARAM;

    /**
     * SpEL 表达式（当 keyStrategy = EXPRESSION 时生效）
     */
    String expression() default "";

    /**
     * 过期时间
     */
    long timeout() default 5;

    /**
     * 时间单位
     */
    TimeUnit timeUnit() default TimeUnit.SECONDS;

    /**
     * 重复提交时的提示消息
     */
    String message() default "请勿重复提交";

    /**
     * 返回的 {@link java.util.concurrent.CompletionStage} 异常完成时，是否按原令牌尝试释放幂等锁。
     * 仅适用于失败后可安全重试的业务。取消和超时不保证后台任务已停止，仍保留锁至过期。
     * 识别最多 16 层 CompletionException / ExecutionException，包装过深或缺少原因时保留锁。
     * <p>默认关闭。开启后在完成回调中同步访问 Redis，不适用于不能阻塞的完成线程。
     */
    boolean releaseOnAsyncFailure() default false;
}
