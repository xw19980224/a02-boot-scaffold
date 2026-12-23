package com.a02.boot.framework.web.trace;

import org.slf4j.MDC;
import org.springframework.core.task.TaskDecorator;
import org.springframework.lang.NonNull;

import static com.a02.boot.framework.common.constants.CommonConstants.TRACE_ID;

/**
 * 只传递提交时的 traceId，任务结束后恢复执行线程的原值，兼容线程复用和调用者直接执行。
 */
public final class TraceIdTaskDecorator implements TaskDecorator {

    @Override
    @NonNull
    public Runnable decorate(@NonNull Runnable task) {
        String submitted = MDC.get(TRACE_ID);
        return () -> {
            String previous = MDC.get(TRACE_ID);
            try {
                setTraceId(submitted);
                task.run();
            } finally {
                setTraceId(previous);
            }
        };
    }

    private static void setTraceId(String traceId) {
        if (traceId == null) {
            MDC.remove(TRACE_ID);
        } else {
            MDC.put(TRACE_ID, traceId);
        }
    }
}
