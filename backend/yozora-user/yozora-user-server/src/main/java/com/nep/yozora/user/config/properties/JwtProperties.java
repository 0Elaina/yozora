package com.nep.yozora.user.config.properties;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotBlank;

@Validated
@ConfigurationProperties(prefix = "yozora.jwt")
public record JwtProperties(
        @NotBlank(message = "JWT 密钥不能为空") String secret,
        String issuer,
        Duration accessTtl,
        Duration refreshTtl,
        Duration clockSkew) {
    public JwtProperties {
        issuer = !StringUtils.hasText(issuer) ? "yozora" : issuer.strip();
        if (accessTtl == null || !accessTtl.isPositive()) {
            accessTtl = Duration.ofMinutes(15L);
        }
        if (refreshTtl == null || !refreshTtl.isPositive()) {
            refreshTtl = Duration.ofDays(7L);
        }
        if (clockSkew == null || clockSkew.isNegative()) {
            clockSkew = Duration.ofSeconds(30L);
        }
    }
}
