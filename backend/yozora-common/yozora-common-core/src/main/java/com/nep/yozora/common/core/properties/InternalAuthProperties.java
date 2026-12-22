package com.nep.yozora.common.core.properties;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

/**
 * 跨服务内部接口共享密钥配置，用于保护 /internal/** 内部 RPC 接口
 */
@ConfigurationProperties(prefix = "yozora.internal.auth")
public record InternalAuthProperties(String token) {

    public InternalAuthProperties {
        token = StringUtils.hasText(token) ? token.strip() : null;
    }

    /**
     * 判断是否已配置非空内部访问密钥
     */
    public boolean isConfigured() {
        return StringUtils.hasText(token);
    }

    /**
     * 使用常量时间比对校验请求携带的内部密钥，未配置时默认拒绝（fail-closed）
     *
     * @param candidate 请求头传入的候选密钥
     * @return 是否匹配当前配置的内部密钥
     */
    public boolean matches(String candidate) {
        if (!isConfigured() || !StringUtils.hasText(candidate)) {
            return false;
        }
        return MessageDigest.isEqual(
                token.getBytes(StandardCharsets.UTF_8),
                candidate.strip().getBytes(StandardCharsets.UTF_8));
    }
}
