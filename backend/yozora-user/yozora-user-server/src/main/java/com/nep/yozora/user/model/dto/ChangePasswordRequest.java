package com.nep.yozora.user.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 用户修改登录密码请求
 */
public record ChangePasswordRequest(
        @NotBlank(message = "当前密码不能为空")
        @Size(max = 128, message = "当前密码长度不能超过 128 个字符")
        String currentPassword,

        @NotBlank(message = "新密码不能为空")
        @Size(min = 8, max = 64, message = "新密码长度须在 8 到 64 个字符之间")
        @Pattern(regexp = "^[\\x21-\\x7E]+$", message = "新密码仅支持英文字母、数字及常见英文符号，不能包含空格或中文")
        String newPassword) {
}
