package com.nep.yozora.common.jwt.model;

import com.nep.yozora.common.core.context.AuthAccount;

/**
 * 访问令牌验签载荷
 *
 * @param account   已验签的账号身份信息
 * @param sessionId 关联的登录会话 ID
 */
public record JwtAccessPayload(
        AuthAccount account,
        Long sessionId) {
}
