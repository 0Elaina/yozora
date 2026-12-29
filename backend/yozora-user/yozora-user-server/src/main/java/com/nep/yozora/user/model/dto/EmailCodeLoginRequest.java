package com.nep.yozora.user.model.dto;

import com.nep.yozora.user.model.enums.RefreshTokenMode;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * C 端用户邮箱验证码登录请求
 */
public record EmailCodeLoginRequest(
        @NotBlank(message = "邮箱不能为空")
        @Email(message = "邮箱格式不正确")
        @Size(max = 255, message = "邮箱长度不能超过 255 个字符")
        String email,

        @NotBlank(message = "验证码不能为空")
        @Pattern(regexp = "^\\d{6}$", message = "验证码须为 6 位数字")
        String code,

        @NotNull(message = "刷新令牌传输模式不能为空")
        RefreshTokenMode refreshTokenMode) {
}
