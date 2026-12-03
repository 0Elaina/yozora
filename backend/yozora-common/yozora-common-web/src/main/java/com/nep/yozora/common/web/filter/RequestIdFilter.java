package com.nep.yozora.common.web.filter;

import java.io.IOException;

import org.slf4j.MDC;
import org.springframework.web.filter.OncePerRequestFilter;

import com.nep.yozora.common.core.context.TraceHeaders;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 请求 ID 过滤器，在单次请求生命周期内维护日志 MDC 与响应头中的请求标识
 */
public class RequestIdFilter extends OncePerRequestFilter {

    /**
     * 解析或生成请求 ID，写入日志 MDC 与响应头并在请求结束后清理上下文
     *
     * @param request     HTTP 请求对象
     * @param response    HTTP 响应对象
     * @param filterChain 过滤器链
     * @throws ServletException Servlet 处理异常
     * @throws IOException      IO 异常
     */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        // 规范化或生成本次请求的唯一标识
        String requestId = TraceHeaders.normalizeOrGenerate(request.getHeader(TraceHeaders.REQUEST_ID));
        // 写入日志 MDC 与响应头以便链路追踪
        MDC.put(TraceHeaders.MDC_KEY, requestId);
        response.setHeader(TraceHeaders.REQUEST_ID, requestId);

        try {
            filterChain.doFilter(request, response);
        } finally {
            // 请求结束后清理 MDC，避免线程复用导致上下文污染
            MDC.remove(TraceHeaders.MDC_KEY);
        }
    }

}