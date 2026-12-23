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
 * <p>日志 pattern 通过 {@code %X{traceId}} 输出该值。请求结束后在 {@code finally} 中清理 MDC，
 * 避免 Servlet 线程复用时把上一个请求的 traceId 带到下一个请求。
 *
 * <p>过滤器只覆盖同步请求。使用 Boot 任务执行器时，可通过
 * {@code a02.web.trace.task-decorator-enabled=true} 启用 {@link TraceIdTaskDecorator}。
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

        MDC.put(TRACE_ID, traceId);
        response.setHeader(TRACE_ID_HEADER, traceId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(TRACE_ID);
        }
    }
}
