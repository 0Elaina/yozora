package com.nep.yozora.user.oauth.provider;

import com.nep.yozora.user.config.properties.OAuthProperties;
import com.nep.yozora.user.oauth.model.OAuthProvider;
import com.nep.yozora.user.oauth.model.OAuthUserProfile;

/**
 * 第三方 OAuth 2.0 提供方客户端抽象
 */
public interface OAuthProviderClient {

    OAuthProvider provider();

    /**
     * 构造带 state 与 PKCE S256 挑战码的第三方授权页 URL
     */
    String buildAuthorizeUrl(OAuthProperties.ProviderConfig config, String state, String codeChallenge);

    /**
     * 使用授权码与 PKCE code_verifier 换取第三方标准化用户信息（仅采信已验证邮箱）
     */
    OAuthUserProfile exchangeCodeForProfile(OAuthProperties.ProviderConfig config, String code, String codeVerifier);
}
