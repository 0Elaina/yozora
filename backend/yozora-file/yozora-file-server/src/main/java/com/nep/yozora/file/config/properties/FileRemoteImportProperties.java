package com.nep.yozora.file.config.properties;

import java.time.Duration;
import java.util.List;
import java.util.Locale;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.StringUtils;
import org.springframework.util.unit.DataSize;

/**
 * 内部远程 URL 转存安全与传输配置
 */
@ConfigurationProperties(prefix = "yozora.file.remote-import")
public record FileRemoteImportProperties(
        @DefaultValue("lain.bgm.tv") List<String> allowedHosts,
        @DefaultValue("5s") Duration connectTimeout,
        @DefaultValue("15s") Duration readTimeout,
        @DefaultValue("10MB") DataSize maxSize,
        @DefaultValue("3") int maxRedirects,
        @DefaultValue("yozora-file/1.0") String userAgent,
        String proxyHost,
        Integer proxyPort) {

    public FileRemoteImportProperties {
        allowedHosts = allowedHosts == null
                ? List.of()
                : allowedHosts.stream()
                        .filter(StringUtils::hasText)
                        .map(host -> host.strip().toLowerCase(Locale.ROOT))
                        .distinct()
                        .toList();
        connectTimeout = connectTimeout != null && connectTimeout.isPositive() ? connectTimeout : Duration.ofSeconds(5);
        readTimeout = readTimeout != null && readTimeout.isPositive() ? readTimeout : Duration.ofSeconds(15);
        maxSize = maxSize != null && maxSize.toBytes() > 0 ? maxSize : DataSize.ofMegabytes(10);
        maxRedirects = Math.clamp(maxRedirects, 0, 5);
        userAgent = StringUtils.hasText(userAgent) ? userAgent.strip() : "yozora-file/1.0";
    }

    public boolean isHostAllowed(String host) {
        if (!StringUtils.hasText(host) || allowedHosts.isEmpty()) {
            return false;
        }
        String normalized = host.strip().toLowerCase(Locale.ROOT);
        for (String allowed : allowedHosts) {
            if (allowed.startsWith("*.")) {
                String suffix = allowed.substring(1);
                if (normalized.endsWith(suffix) && normalized.length() > suffix.length()) {
                    return true;
                }
            } else if (normalized.equals(allowed)) {
                return true;
            }
        }
        return false;
    }

    public boolean hasProxy() {
        return StringUtils.hasText(proxyHost) && proxyPort != null && proxyPort > 0 && proxyPort <= 65535;
    }
}
