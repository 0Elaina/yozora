package com.nep.yozora.common.jwt.model;

import com.nep.yozora.common.core.context.AccountType;

/**
 * 刷新令牌验签载荷
 *
 * @param accountId   账号主键 ID
 * @param accountType 账号类型
 * @param sessionId   关联的登录会话 ID
 * @param jti         刷新令牌唯一标识
 */
public record JwtRefreshPayload(
        Long accountId,
        AccountType accountType,
        Long sessionId,
        String jti) {
}
