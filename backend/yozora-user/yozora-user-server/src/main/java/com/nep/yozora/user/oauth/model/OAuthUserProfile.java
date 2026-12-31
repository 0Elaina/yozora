package com.nep.yozora.user.oauth.model;

/**
 * 第三方 OAuth 换取到的标准化用户身份信息
 */
public record OAuthUserProfile(
        OAuthProvider provider,
        String providerUserId,
        String providerUsername,
        String verifiedEmail,
        String nickname) {
}
