package com.nep.yozora.user.oauth.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 已登录用户使用一次性 OAuth 换票凭证完成第三方账号绑定请求
 */
public record OAuthCompleteBindRequest(
        @NotBlank(message = "授权凭证不能为空")
        @Size(max = 128, message = "授权凭证长度无效")
        String ticket) {
}
