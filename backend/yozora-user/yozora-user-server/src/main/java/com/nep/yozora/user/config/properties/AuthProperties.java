package com.nep.yozora.user.config.properties;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.StringUtils;

@ConfigurationProperties(prefix = "yozora.auth")
public record AuthProperties(
        @DefaultValue("5") int loginMaxAttempts,
        @DefaultValue("15m") Duration loginLockTtl,
        @DefaultValue("10s") Duration refreshGraceTtl,
        @DefaultValue BootstrapAdmin bootstrapAdmin,
        @DefaultValue RefreshCookie refreshCookie,
        @DefaultValue SessionCleanup sessionCleanup,
        @DefaultValue EmailCode emailCode) {

    public record BootstrapAdmin(
            @DefaultValue("false") boolean enabled,
            String username,
            String password,
            String nickname) {
    }

    public record RefreshCookie(
            String domain,
            @DefaultValue("false") boolean secure,
            @DefaultValue("Lax") String sameSite,
            Endpoint user,
            Endpoint admin) {

        public RefreshCookie {
            user = Endpoint.orDefault(user, "yozora_rt", "/api/v1/auth");
            admin = Endpoint.orDefault(admin, "yozora_admin_rt", "/api/v1/admin/auth");
        }

        public record Endpoint(String name, String path) {
            private static Endpoint orDefault(Endpoint current, String defaultName, String defaultPath) {
                if (current == null) {
                    return new Endpoint(defaultName, defaultPath);
                }
                return new Endpoint(
                        StringUtils.hasText(current.name()) ? current.name().strip() : defaultName,
                        StringUtils.hasText(current.path()) ? current.path().strip() : defaultPath);
            }
        }
    }

    public record SessionCleanup(
            @DefaultValue("false") boolean enabled,
            @DefaultValue("0 0 4 * * *") String cron,
            @DefaultValue("7d") Duration retention,
            @DefaultValue("500") int batchSize) {
    }

    public record EmailCode(
            @DefaultValue("6") int codeLength,
            @DefaultValue("5m") Duration codeTtl,
            @DefaultValue("60s") Duration cooldown,
            @DefaultValue("5") int maxVerifyAttempts,
            @DefaultValue("15") int dailyLimitPerEmail,
            String mailFrom,
            @DefaultValue("Yozora") String mailFromName) {
    }
}
