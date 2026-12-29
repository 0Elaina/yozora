package com.nep.yozora.user.model.dto;

import com.nep.yozora.user.model.enums.EmailCodePurpose;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 公开场景发送邮箱验证码请求
 */
public record SendEmailCodeRequest(
        @NotBlank(message = "邮箱不能为空")
        @Email(message = "邮箱格式不正确")
        @Size(max = 255, message = "邮箱长度不能超过 255 个字符")
        String email,

        @NotNull(message = "验证码用途不能为空")
        EmailCodePurpose purpose) {
}
