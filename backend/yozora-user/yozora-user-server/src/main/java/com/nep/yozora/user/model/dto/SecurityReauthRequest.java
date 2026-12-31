package com.nep.yozora.user.model.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 敏感操作当前身份核验请求（已有密码账号填 currentPassword，无密码账号填当前绑定邮箱 6 位安全验证码）
 */
public record SecurityReauthRequest(
        @Size(max = 128, message = "当前密码长度不能超过 128 个字符")
        String currentPassword,

        @Pattern(regexp = "^(\\d{6})?$", message = "安全验证码须为 6 位数字")
        String verificationCode) {
}
