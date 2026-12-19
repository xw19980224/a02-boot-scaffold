package com.a02.boot.framework.web.trace;

import cn.hutool.core.lang.UUID;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.NonNull;
import org.slf4j.MDC;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

import static com.a02.boot.framework.common.constants.CommonConstants.TRACE_ID;
import static com.a02.boot.framework.common.constants.CommonConstants.TRACE_ID_HEADER;

/**
 * 为每个请求生成或复用 traceId，并写入日志 MDC。
 *
 * <p>过滤器从请求头 {@code X-Trace-Id} 读取 traceId：有值则复用，没有则生成一个 32 位 UUID。
 * 随后把 traceId 放入 MDC 的 {@code traceId} 键，并回写到响应头，方便客户端和日志使用同一个值排查问题。
 *
 * <p>日志 pattern 通过 {@code %X{traceId}} 输出该值。退出过滤器时恢复外层的 traceId，
 * 如果进入时没有该键，则移除本次请求写入的值。
 *
 * <p>注意：这里只覆盖同步请求链路；异步请求需要自行传递 traceId。
 *
 * @author a02-boot
 */
public class TraceIdFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        String traceId = request.getHeader(TRACE_ID_HEADER);
        if (traceId == null || traceId.isBlank()) {
            traceId = UUID.fastUUID().toString(true);
        }

        String previousTraceId = MDC.get(TRACE_ID);
        MDC.put(TRACE_ID, traceId);
        try {
            response.setHeader(TRACE_ID_HEADER, traceId);
            filterChain.doFilter(request, response);
        } finally {
            if (previousTraceId == null) {
                MDC.remove(TRACE_ID);
            } else {
                MDC.put(TRACE_ID, previousTraceId);
            }
        }
    }
}
