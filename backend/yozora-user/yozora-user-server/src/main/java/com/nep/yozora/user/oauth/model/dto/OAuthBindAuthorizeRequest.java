package com.nep.yozora.user.oauth.model.dto;

import jakarta.validation.constraints.Size;

/**
 * 已登录用户发起第三方账号绑定授权请求（已有密码账号须校验当前密码）
 */
public record OAuthBindAuthorizeRequest(
        @Size(max = 128, message = "当前密码长度不能超过 128 个字符")
        String currentPassword) {
}
