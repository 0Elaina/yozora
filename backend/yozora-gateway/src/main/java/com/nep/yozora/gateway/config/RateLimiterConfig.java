package com.nep.yozora.gateway.config;

import java.net.InetAddress;
import java.net.InetSocketAddress;

import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;

import com.nep.yozora.common.core.context.AuthAccount;
import com.nep.yozora.gateway.filter.JwtAuthGlobalFilter;

import reactor.core.publisher.Mono;

/**
 * 网关限流配置类，提供基于账户与客户端 IP 的限流键解析器
 */
@Configuration(proxyBeanMethods = false)
public class RateLimiterConfig {
    private static final String IP_KEY_PREFIX = "ip:";
    private static final String UNKNOWN_IP = "unknown";
    private static final String ACCOUNT_KEY_PREFIX = "account:";

    /**
     * 优先基于已认证账户 ID、未认证时降级为客户端 IP 的限流键解析器
     *
     * @return 账户或 IP 维度限流键解析器
     */
    @Bean
    @Primary
    KeyResolver accountOrIpKeyResolver() {
        return exchange -> {
            // 已通过认证过滤器时按账户维度限流，否则降级按客户端 IP 限流
            AuthAccount account = exchange.getAttribute(JwtAuthGlobalFilter.ATTR_AUTH_ACCOUNT);
            if (account != null) {
                return Mono.just(ACCOUNT_KEY_PREFIX + account.accountId());
            }
            return Mono.just(IP_KEY_PREFIX + resolveClientIp(exchange));
        };
    }

    /**
     * 基于客户端 IP 的限流键解析器
     *
     * @return IP 维度限流键解析器
     */
    @Bean
    KeyResolver ipKeyResolver() {
        return exchange -> Mono.just(IP_KEY_PREFIX + resolveClientIp(exchange));
    }

    /**
     * 解析客户端 IP 地址
     *
     * @param exchange 当前请求的上下文交换对象
     * @return 客户端 IP 地址，无法解析时返回默认值
     */
    private String resolveClientIp(ServerWebExchange exchange) {
        InetSocketAddress remoteAddress = exchange.getRequest().getRemoteAddress();
        if (remoteAddress == null) {
            return UNKNOWN_IP;
        }

        // 优先从已解析的 InetAddress 获取标准 IP 字符串
        InetAddress address = remoteAddress.getAddress();
        if (address != null && StringUtils.hasText(address.getHostAddress())) {
            return address.getHostAddress();
        }

        // 未解析为 InetAddress 时降级使用主机字符串
        String hostString = remoteAddress.getHostString();
        if (StringUtils.hasText(hostString)) {
            return hostString;
        }
        return UNKNOWN_IP;
    }
}