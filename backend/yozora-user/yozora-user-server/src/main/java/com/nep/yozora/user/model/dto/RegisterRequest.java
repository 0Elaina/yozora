package com.nep.yozora.user.model.dto;

import com.nep.yozora.user.model.enums.RefreshTokenMode;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * C 端用户注册请求
 */
public record RegisterRequest(
        @NotBlank(message = "用户名不能为空")
        @Size(min = 3, max = 40, message = "用户名长度须在 3 到 40 个字符之间")
        @Pattern(regexp = "^[a-zA-Z0-9_-]+$", message = "用户名仅支持字母、数字、下划线和连字符")
        String username,

        @NotBlank(message = "密码不能为空")
        @Size(min = 8, max = 64, message = "密码长度须在 8 到 64 个字符之间")
        @Pattern(regexp = "^[\\x21-\\x7E]+$", message = "密码仅支持英文字母、数字及常见英文符号，不能包含空格或中文")
        String password,

        @Size(max = 48, message = "昵称长度不能超过 48 个字符")
        String nickname,

        @NotNull(message = "刷新令牌传输模式不能为空")
        RefreshTokenMode refreshTokenMode) {
}
