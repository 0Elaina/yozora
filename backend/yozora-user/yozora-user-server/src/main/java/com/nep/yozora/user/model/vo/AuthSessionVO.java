package com.nep.yozora.user.model.vo;

import java.time.OffsetDateTime;

import com.nep.yozora.user.model.entity.AuthSession;

import lombok.Builder;

/**
 * 活跃登录会话视图
 */
@Builder
public record AuthSessionVO(
        String sessionId,
        String userAgent,
        String ipAddress,
        OffsetDateTime createdAt,
        OffsetDateTime expiresAt,
        boolean current) {

    public static AuthSessionVO of(AuthSession session, Long currentSessionId) {
        return builder()
                .sessionId(String.valueOf(session.getId()))
                .userAgent(session.getUserAgent())
                .ipAddress(session.getIpAddress())
                .createdAt(session.getCreatedAt())
                .expiresAt(session.getExpiresAt())
                .current(currentSessionId != null && currentSessionId.equals(session.getId()))
                .build();
    }
}
