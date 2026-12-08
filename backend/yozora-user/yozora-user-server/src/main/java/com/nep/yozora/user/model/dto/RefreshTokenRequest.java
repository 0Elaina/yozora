package com.nep.yozora.user.model.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 刷新令牌请求（供刷新续期与退出登录共用）
 */
public record RefreshTokenRequest(
        @NotBlank(message = "刷新令牌不能为空")
        String refreshToken) {
}
