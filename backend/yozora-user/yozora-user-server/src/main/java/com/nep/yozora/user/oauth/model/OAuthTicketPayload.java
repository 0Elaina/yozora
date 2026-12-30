package com.nep.yozora.user.oauth.model;

/**
 * Redis 中暂存的 OAuth 回调一次性换票载荷（TTL 60 秒）
 */
public record OAuthTicketPayload(
        OAuthAction action,
        OAuthProvider provider,
        String providerUserId,
        String providerUsername,
        String verifiedEmail,
        String nickname,
        String browserNonce,
        Long ownerUserId,
        Long sessionId,
        String redirectPath) {
}
