package com.nep.yozora.user.oauth.model.dto;

import com.nep.yozora.user.model.enums.RefreshTokenMode;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 使用一次性 OAuth 换票凭证换取站内登录令牌请求
 */
public record OAuthExchangeRequest(
        @NotBlank(message = "授权凭证不能为空")
        @Size(max = 128, message = "授权凭证长度无效")
        String ticket,

        @NotNull(message = "刷新令牌传输模式不能为空")
        RefreshTokenMode refreshTokenMode) {
}
