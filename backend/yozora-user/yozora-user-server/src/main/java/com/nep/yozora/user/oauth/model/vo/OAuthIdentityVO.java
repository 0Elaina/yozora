package com.nep.yozora.user.oauth.model.vo;

import java.time.OffsetDateTime;

import com.nep.yozora.user.oauth.model.OAuthProvider;
import com.nep.yozora.user.oauth.model.UserOAuthIdentity;

import lombok.Builder;

/**
 * 用户第三方 OAuth 绑定信息视图（复用在 C 端安全页与管理端用户详情）
 */
@Builder
public record OAuthIdentityVO(
        OAuthProvider provider,
        String providerUsername,
        String providerEmail,
        OffsetDateTime boundAt) {

    public static OAuthIdentityVO of(UserOAuthIdentity identity) {
        return builder()
                .provider(identity.getProvider())
                .providerUsername(identity.getProviderUsername())
                .providerEmail(identity.getProviderEmail())
                .boundAt(identity.getCreatedAt())
                .build();
    }
}
