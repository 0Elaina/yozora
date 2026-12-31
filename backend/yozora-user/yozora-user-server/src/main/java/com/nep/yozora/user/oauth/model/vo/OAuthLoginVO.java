package com.nep.yozora.user.oauth.model.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.nep.yozora.user.model.vo.AuthAccountVO;
import com.nep.yozora.user.model.vo.AuthTokenVO;

import lombok.Builder;

/**
 * OAuth 换票登录响应视图（兼容 AuthTokenVO 结构并附带站内回跳路径）
 */
@Builder
public record OAuthLoginVO(
        String accessToken,
        long expiresIn,
        @JsonInclude(JsonInclude.Include.NON_NULL) String refreshToken,
        long refreshExpiresIn,
        AuthAccountVO account,
        String redirectPath) {

    public static OAuthLoginVO of(AuthTokenVO token, String redirectPath) {
        return builder()
                .accessToken(token.accessToken())
                .expiresIn(token.expiresIn())
                .refreshToken(token.refreshToken())
                .refreshExpiresIn(token.refreshExpiresIn())
                .account(token.account())
                .redirectPath(redirectPath)
                .build();
    }

    public OAuthLoginVO hideRT() {
        return builder()
                .accessToken(accessToken)
                .expiresIn(expiresIn)
                .refreshToken(null)
                .refreshExpiresIn(refreshExpiresIn)
                .account(account)
                .redirectPath(redirectPath)
                .build();
    }
}
