package com.nep.yozora.common.web.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

/**
 * 公开文件存储基础访问配置，复用 yozora.file.storage.public-base-url 统一键位
 */
@ConfigurationProperties(prefix = "yozora.file.storage")
public record YozoraFileProperties(
        String publicBaseUrl) {

    private static final String DEFAULT_PUBLIC_BASE_URL = "http://localhost:9000/yozora-public";

    public YozoraFileProperties {
        if (!StringUtils.hasText(publicBaseUrl)) {
            publicBaseUrl = DEFAULT_PUBLIC_BASE_URL;
        } else {
            publicBaseUrl = publicBaseUrl.strip().replaceAll("/+$", "");
        }
    }
}
