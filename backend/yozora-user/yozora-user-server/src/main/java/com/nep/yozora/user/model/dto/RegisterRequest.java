package com.nep.yozora.user.model.dto;

import com.nep.yozora.user.model.enums.RefreshTokenMode;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * C 端用户邮箱注册请求（用户名由服务端自动分配）
 */
public record RegisterRequest(
        @NotBlank(message = "邮箱不能为空")
        @Email(message = "邮箱格式不正确")
        @Size(max = 255, message = "邮箱长度不能超过 255 个字符")
        String email,

        @NotBlank(message = "验证码不能为空")
        @Pattern(regexp = "^\\d{6}$", message = "验证码须为 6 位数字")
        String code,

        @NotBlank(message = "密码不能为空")
        @Size(min = 8, max = 64, message = "密码长度须在 8 到 64 个字符之间")
        @Pattern(regexp = "^[\\x21-\\x7E]+$", message = "密码仅支持英文字母、数字及常见英文符号，不能包含空格或中文")
        String password,

        @Size(max = 48, message = "昵称长度不能超过 48 个字符")
        String nickname,

        @NotNull(message = "刷新令牌传输模式不能为空")
        RefreshTokenMode refreshTokenMode) {
}
