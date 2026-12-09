package com.nep.yozora.common.web.file;

import org.springframework.util.StringUtils;

import com.nep.yozora.common.web.properties.YozoraFileProperties;

import lombok.RequiredArgsConstructor;

/**
 * 公开文件地址解析器，将桶内相对 objectKey 拼接为可访问地址（兼容完整外链）
 */
@RequiredArgsConstructor
public class FileUrlResolver {

    private final YozoraFileProperties properties;

    /**
     * 解析公开文件访问地址
     *
     * @param objectKeyOrUrl 桶内相对路径或完整 http(s) 外链
     * @return 可直接渲染的公开访问地址，入参为空白时返回 null
     */
    public String resolvePublicUrl(String objectKeyOrUrl) {
        if (!StringUtils.hasText(objectKeyOrUrl)) {
            return null;
        }
        String trimmed = objectKeyOrUrl.strip();
        if (trimmed.regionMatches(true, 0, "http://", 0, 7)
                || trimmed.regionMatches(true, 0, "https://", 0, 8)) {
            return trimmed;
        }
        String normalizedKey = trimmed.replaceFirst("^/+", "");
        return properties.publicBaseUrl() + "/" + normalizedKey;
    }
}
