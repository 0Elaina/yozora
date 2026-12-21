package com.nep.yozora.anime.sync.model.dto;

import com.nep.yozora.anime.sync.model.enums.ExternalSource;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 手工绑定或更新番剧外部源映射请求
 */
public record SaveExternalMappingRequest(
        ExternalSource source,
        @NotBlank(message = "外部番剧 ID 不能为空") @Size(max = 64, message = "外部番剧 ID 不能超过 64 个字符") String externalId,
        @Size(max = 512, message = "外部链接不能超过 512 个字符") String externalUrl,
        Boolean autoSyncEnabled) {

    public ExternalSource resolvedSource() {
        return source != null ? source : ExternalSource.BANGUMI;
    }

    public boolean resolvedAutoSyncEnabled() {
        return autoSyncEnabled == null || autoSyncEnabled;
    }
}
