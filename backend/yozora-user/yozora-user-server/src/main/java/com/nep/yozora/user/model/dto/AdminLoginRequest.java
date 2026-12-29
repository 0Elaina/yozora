package com.nep.yozora.user.model.dto;

import com.nep.yozora.user.model.enums.RefreshTokenMode;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 管理端管理员登录请求
 */
public record AdminLoginRequest(
        @NotBlank(message = "用户名不能为空")
        @Size(max = 64, message = "用户名长度不能超过 64 个字符")
        String username,

        @NotBlank(message = "密码不能为空")
        @Size(max = 128, message = "密码长度不能超过 128 个字符")
        String password,

        @NotNull(message = "刷新令牌传输模式不能为空")
        RefreshTokenMode refreshTokenMode) {
}
