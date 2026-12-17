package com.nep.yozora.user.model.vo;

import com.fasterxml.jackson.annotation.JsonInclude;

import lombok.Builder;

/**
 * 双令牌认证响应视图
 */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AuthTokenVO(
        String accessToken,
        long expiresIn,
        String refreshToken,
        long refreshExpiresIn,
        AuthAccountVO account) {

    public AuthTokenVO hideRT() {
        return builder()
                .accessToken(accessToken)
                .expiresIn(expiresIn)
                .refreshToken(null)
                .refreshExpiresIn(refreshExpiresIn)
                .account(account)
                .build();
    }
}
