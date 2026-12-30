package com.nep.yozora.user.config.properties;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.StringUtils;

import com.nep.yozora.user.oauth.model.OAuthProvider;

/**
 * C 端第三方 OAuth 2.0 认证配置
 */
@ConfigurationProperties(prefix = "yozora.auth.oauth")
public record OAuthProperties(
        @DefaultValue("http://web.localhost:5173/auth/oauth/callback") String frontendCallbackUrl,
        @DefaultValue("5m") Duration stateTtl,
        @DefaultValue("60s") Duration ticketTtl,
        @DefaultValue("5s") Duration connectTimeout,
        @DefaultValue("10s") Duration readTimeout,
        String proxyHost,
        Integer proxyPort,
        @DefaultValue ProviderConfig github,
        @DefaultValue ProviderConfig google) {

    public boolean hasProxy() {
        return StringUtils.hasText(proxyHost) && proxyPort != null && proxyPort > 0 && proxyPort <= 65535;
    }

    public ProviderConfig provider(OAuthProvider provider) {
        return switch (provider) {
            case GITHUB -> github;
            case GOOGLE -> google;
        };
    }

    public record ProviderConfig(
            @DefaultValue("false") boolean enabled,
            String clientId,
            String clientSecret,
            String redirectUri) {

        public boolean isReady() {
            return enabled
                    && StringUtils.hasText(clientId)
                    && StringUtils.hasText(clientSecret)
                    && StringUtils.hasText(redirectUri);
        }
    }
}
