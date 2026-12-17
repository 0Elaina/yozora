package com.nep.yozora.user.model.dto;

import com.nep.yozora.user.model.enums.RefreshTokenMode;

import jakarta.validation.constraints.NotNull;

/**
 * 刷新令牌请求（供刷新续期与退出登录共用；COOKIE 模式仅传模式，JSON 模式同时传 refreshToken）
 */
public record RefreshTokenRequest(
        @NotNull(message = "刷新令牌传输模式不能为空")
        RefreshTokenMode refreshTokenMode,

        String refreshToken) {
}
