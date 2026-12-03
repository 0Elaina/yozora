package com.nep.yozora.gateway.filter;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import com.nep.yozora.common.core.context.TraceHeaders;

import reactor.core.publisher.Mono;

/**
 * 网关全局请求 ID 过滤器，统一规范化或生成请求标识，透传至下游服务并写回响应头
 */
@Component
public class RequestIdGlobalFilter implements GlobalFilter, Ordered {

    /**
     * 获取过滤器执行优先级，以最高优先级确保最先执行
     *
     * @return 最高优先级常量
     */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    /**
     * 提取或生成请求 ID，写入下游转发请求头并在响应提交前写回响应头
     *
     * @param exchange 网关请求上下文
     * @param chain    网关过滤器链
     * @return 异步过滤结果
     */
    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        // 从请求头读取请求 ID，缺失或非法时自动生成
        String requestId = TraceHeaders
                .normalizeOrGenerate(exchange.getRequest().getHeaders().getFirst(TraceHeaders.REQUEST_ID));

        // 将规范化后的请求 ID 写入下游转发请求头
        ServerHttpRequest mutateRequest = exchange
                .getRequest()
                .mutate()
                .headers(headers -> headers.set(TraceHeaders.REQUEST_ID, requestId))
                .build();

        // 在响应提交前写入请求 ID 响应头，避免下游响应头覆盖或丢失
        exchange.getResponse().beforeCommit(() -> {
            exchange
                    .getResponse()
                    .getHeaders()
                    .set(TraceHeaders.REQUEST_ID, requestId);
            return Mono.empty();
        });

        // 使用更新后的请求继续执行过滤器链
        return chain.filter(exchange.mutate().request(mutateRequest).build());
    }

}