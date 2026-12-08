package com.nep.yozora.user.config.properties;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "yozora.auth")
public record AuthProperties(
        Integer loginMaxAttempts,
        Duration loginLockTtl,
        BootstrapAdmin bootstrapAdmin) {

    public record BootstrapAdmin(
            boolean enabled,
            String username,
            String password,
            String nickname) {

    }

    public AuthProperties {
        if (loginMaxAttempts == null || loginMaxAttempts <= 0) {
            loginMaxAttempts = 5;
        }
        if (loginLockTtl == null || !loginLockTtl.isPositive()) {
            loginLockTtl = Duration.ofMinutes(15);
        }
        if (bootstrapAdmin == null) {
            bootstrapAdmin = new BootstrapAdmin(false, null, null, null);
        }
    }
}
