package com.nep.yozora.gateway.filter;

import java.util.Set;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.server.PathContainer;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;

import com.nep.yozora.common.core.context.AuthAccount;
import com.nep.yozora.common.core.context.AuthHeaders;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.jwt.JwtTokenCodec;
import com.nep.yozora.common.jwt.model.JwtAccessPayload;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

/**
 * 网关全局 JWT 认证过滤器，负责解析访问令牌、校验管理端权限并向下游透传认证请求头
 */
@Component
@RequiredArgsConstructor
public class JwtAuthGlobalFilter implements GlobalFilter, Ordered {
    public static final String ATTR_AUTH_ACCOUNT = "yozora.gateway.authAccount";
    private static final String BEARER_PREFIX = "Bearer ";
    private static final String ADMIN_PATH_ROOT = "/api/v1/admin";
    private static final String ADMIN_PATH_PREFIX = "/api/v1/admin/";
    private static final String PUBLIC_OAUTH_PATH_PREFIX = "/api/v1/auth/oauth/";
    private static final Set<String> SKIP_AUTH_PATHS = Set.of(
            "/api/v1/auth/email-codes",
            "/api/v1/auth/register",
            "/api/v1/auth/login",
            "/api/v1/auth/login/email-code",
            "/api/v1/auth/password/reset",
            "/api/v1/auth/refresh",
            "/api/v1/auth/logout",
            "/api/v1/admin/auth/login",
            "/api/v1/admin/auth/refresh",
            "/api/v1/admin/auth/logout");

    private final JwtTokenCodec jwtTokenCodec;

    /**
     * 执行请求认证过滤逻辑并改写下游认证请求头
     *
     * @param exchange 当前网关请求上下文
     * @param chain    网关过滤器链
     * @return 异步过滤执行结果
     */
    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        // 清理上下文中可能残留的认证属性
        exchange.getAttributes().remove(ATTR_AUTH_ACCOUNT);

        String path = resolveNormalizedPath(exchange.getRequest());

        // 预检请求与免认证路径直接放行，同时剥离外部伪造的内部认证头
        if (HttpMethod.OPTIONS.equals(exchange.getRequest().getMethod())
                || SKIP_AUTH_PATHS.contains(path)
                || path.startsWith(PUBLIC_OAUTH_PATH_PREFIX)) {
            ServerHttpRequest cleanedRequest = mutateAuthHeaders(exchange.getRequest(), null);
            return chain.filter(exchange.mutate().request(cleanedRequest).build());
        }

        JwtAccessPayload payload = null;
        String authHeader = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);

        // 存在 Authorization 头时校验 Bearer 格式并执行访问令牌验签
        if (StringUtils.hasText(authHeader)) {
            String normalized = authHeader.strip();
            if (!normalized.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
                return Mono.error(new BusinessException(ApiCode.UNAUTHORIZED));
            }
            String token = normalized.substring(BEARER_PREFIX.length());
            if (!StringUtils.hasText(token)) {
                return Mono.error(new BusinessException(ApiCode.UNAUTHORIZED));
            }
            try {
                payload = jwtTokenCodec.verifyAccessToken(token);
            } catch (BusinessException ex) {
                return Mono.error(ex);
            }
        }

        // 管理端路径强制要求已认证且为管理员账户类型
        if (ADMIN_PATH_ROOT.equals(path) || path.startsWith(ADMIN_PATH_PREFIX)) {
            if (payload == null) {
                return Mono.error(new BusinessException(ApiCode.UNAUTHORIZED));
            }
            if (!payload.account().isAdminAccount()) {
                return Mono.error(new BusinessException(ApiCode.FORBIDDEN));
            }
        }

        // 将认证账户写入上下文并重写透传给下游服务的认证请求头
        if (payload != null) {
            exchange.getAttributes().put(ATTR_AUTH_ACCOUNT, payload.account());
        }
        ServerHttpRequest mutateRequest = mutateAuthHeaders(exchange.getRequest(), payload);
        return chain.filter(exchange.mutate().request(mutateRequest).build());
    }

    /**
     * 指定过滤器执行优先级，确保在业务路由与后续鉴权过滤器之前执行
     *
     * @return 过滤器顺序值
     */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 10;
    }

    /**
     * 清理外部传入的内部认证头并在验签通过时注入可信认证头
     *
     * @param request 原始请求对象
     * @param payload 验签后的访问令牌载荷，为空时仅清理认证头
     * @return 改写请求头后的新请求对象
     */
    private ServerHttpRequest mutateAuthHeaders(ServerHttpRequest request, JwtAccessPayload payload) {
        return request.mutate().headers(headers -> {
            // 先移除所有内部认证与服务间鉴权头，防止客户端伪造身份信息
            headers.remove(AuthHeaders.ACCOUNT_ID);
            headers.remove(AuthHeaders.ACCOUNT_TYPE);
            headers.remove(AuthHeaders.ACCOUNT_ROLE);
            headers.remove(AuthHeaders.SESSION_ID);
            headers.remove(AuthHeaders.INTERNAL_TOKEN);

            // 验签通过后注入网关解析出的可信身份请求头
            if (payload != null) {
                AuthAccount account = payload.account();

                headers.set(AuthHeaders.ACCOUNT_ID, String.valueOf(account.accountId()));
                headers.set(AuthHeaders.ACCOUNT_TYPE, account.accountType().name());
                headers.set(AuthHeaders.ACCOUNT_ROLE, account.role());
                headers.set(AuthHeaders.SESSION_ID, String.valueOf(payload.sessionId()));
            }
        }).build();
    }

    /**
     * 基于 Spring PathContainer 解析解码并去除矩阵参数后的规范化应用内路径，确保与网关路由匹配语义一致
     *
     * @param request 原始请求对象
     * @return 规范化后的解码路径
     */
    private String resolveNormalizedPath(ServerHttpRequest request) {
        StringBuilder normalized = new StringBuilder();
        for (PathContainer.Element element : request.getPath().pathWithinApplication().elements()) {
            if (element instanceof PathContainer.PathSegment segment) {
                normalized.append('/').append(segment.valueToMatch());
            }
        }
        return normalized.isEmpty() ? "/" : normalized.toString();
    }

}