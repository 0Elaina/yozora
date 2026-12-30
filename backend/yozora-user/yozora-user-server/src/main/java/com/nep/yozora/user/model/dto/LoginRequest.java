package com.nep.yozora.user.model.dto;

import com.nep.yozora.user.model.enums.RefreshTokenMode;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * C 端用户密码登录请求（支持邮箱或用户名）
 */
public record LoginRequest(
        @NotBlank(message = "账号不能为空")
        @Size(max = 255, message = "账号长度不能超过 255 个字符")
        String identifier,

        @NotBlank(message = "密码不能为空")
        @Size(max = 128, message = "密码长度不能超过 128 个字符")
        String password,

        @NotNull(message = "刷新令牌传输模式不能为空")
        RefreshTokenMode refreshTokenMode) {
}
