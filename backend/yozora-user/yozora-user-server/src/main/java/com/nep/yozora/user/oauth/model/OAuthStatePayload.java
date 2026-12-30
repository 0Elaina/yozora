package com.nep.yozora.user.oauth.model;

/**
 * Redis 中暂存的 OAuth 授权 state 载荷（一次性消费）
 */
public record OAuthStatePayload(
        OAuthAction action,
        OAuthProvider provider,
        String codeVerifier,
        String browserNonce,
        Long ownerUserId,
        Long sessionId,
        String redirectPath) {
}
