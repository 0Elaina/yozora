package com.nep.yozora.user.model.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 已登录用户绑定或更换邮箱请求（已有密码账号校验 currentPassword，无密码账号校验当前绑定邮箱 6 位安全验证码）
 */
public record UpdateEmailRequest(
        @NotBlank(message = "邮箱不能为空")
        @Email(message = "邮箱格式不正确")
        @Size(max = 255, message = "邮箱长度不能超过 255 个字符")
        String email,

        @NotBlank(message = "验证码不能为空")
        @Pattern(regexp = "^\\d{6}$", message = "验证码须为 6 位数字")
        String code,

        @Size(max = 128, message = "当前密码长度不能超过 128 个字符")
        String currentPassword,

        @Pattern(regexp = "^(\\d{6})?$", message = "安全验证码须为 6 位数字")
        String verificationCode) {
}
