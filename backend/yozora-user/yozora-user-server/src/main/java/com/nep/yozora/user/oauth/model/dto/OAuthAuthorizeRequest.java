package com.nep.yozora.user.oauth.model.dto;

import jakarta.validation.constraints.Size;

/**
 * 发起公开 OAuth 登录授权请求
 */
public record OAuthAuthorizeRequest(
        @Size(max = 256, message = "回跳路径长度不能超过 256 个字符")
        String redirect) {
}
