package com.nep.yozora.user.model;

import org.springframework.util.StringUtils;

/**
 * 客户端请求元数据（自动规范化并按列宽安全截断）
 */
public record ClientMetadata(
        String ipAddress,
        String userAgent) {

    private static final int MAX_IP_LENGTH = 64;
    private static final int MAX_USER_AGENT_LENGTH = 512;

    public ClientMetadata {
        ipAddress = normalize(ipAddress, MAX_IP_LENGTH);
        userAgent = normalize(userAgent, MAX_USER_AGENT_LENGTH);
    }

    private static String normalize(String value, int maxLength) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String stripped = value.strip();
        return stripped.length() > maxLength ? stripped.substring(0, maxLength) : stripped;
    }
}
