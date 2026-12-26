package com.a02.boot.framework.web.trace;

import cn.hutool.core.lang.UUID;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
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

        MDC.put(TRACE_ID, traceId);
        response.setHeader(TRACE_ID_HEADER, traceId);
        try {
            filterChain.doFilter(request, preserveTraceIdOnReset(response, traceId));
        } finally {
            MDC.remove(TRACE_ID);
        }
    }

    private static HttpServletResponse preserveTraceIdOnReset(HttpServletResponse response, String traceId) {
        return new HttpServletResponseWrapper(response) {
            @Override
            public void reset() {
                // 导出文件时可能先清空响应再直接提交，不能等过滤链返回后才补写。
                super.reset();
                setHeader(TRACE_ID_HEADER, traceId);
            }
        };
    }
}
