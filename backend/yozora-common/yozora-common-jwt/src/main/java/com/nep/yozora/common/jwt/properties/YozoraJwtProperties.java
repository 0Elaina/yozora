package com.nep.yozora.common.jwt.properties;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

/**
 * JWT 公共配置属性（供认证服务签发与网关无状态验签共享）
 */
@ConfigurationProperties(prefix = "yozora.jwt")
public record YozoraJwtProperties(
        String secret,
        String issuer,
        Duration accessTtl,
        Duration refreshTtl,
        Duration clockSkew) {

    public YozoraJwtProperties {
        issuer = StringUtils.hasText(issuer) ? issuer.strip() : "yozora";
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
