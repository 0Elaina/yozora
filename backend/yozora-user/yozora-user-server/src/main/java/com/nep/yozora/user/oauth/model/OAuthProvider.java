package com.nep.yozora.user.oauth.model;

import java.util.Locale;

import org.springframework.util.StringUtils;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.user.api.constants.UserApiCode;

/**
 * 支持的第三方 OAuth 2.0 身份提供方
 */
public enum OAuthProvider {
    GITHUB("github", "GitHub"),
    GOOGLE("google", "Google");

    private final String slug;
    private final String displayName;

    OAuthProvider(String slug, String displayName) {
        this.slug = slug;
        this.displayName = displayName;
    }

    public String slug() {
        return slug;
    }

    public String displayName() {
        return displayName;
    }

    /**
     * 解析路径参数或配置中的平台标识（大小写不敏感）
     */
    public static OAuthProvider fromPath(String raw) {
        if (!StringUtils.hasText(raw)) {
            throw new BusinessException(UserApiCode.OAUTH_PROVIDER_NOT_SUPPORTED);
        }
        String normalized = raw.strip().toLowerCase(Locale.ROOT);
        for (OAuthProvider provider : values()) {
            if (provider.slug.equals(normalized)) {
                return provider;
            }
        }
        throw new BusinessException(UserApiCode.OAUTH_PROVIDER_NOT_SUPPORTED);
    }
}
