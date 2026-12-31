package com.nep.yozora.anime.sync.model.dto;

import com.nep.yozora.anime.sync.model.enums.ExternalSource;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 单独切换指定外源映射自动追更开关请求（按当前外部条目 ID 条件更新，防止过期页面覆盖换绑或误建映射）
 */
public record UpdateExternalAutoSyncRequest(
        ExternalSource source,
        @NotBlank(message = "外部番剧 ID 不能为空") @Size(max = 64, message = "外部番剧 ID 不能超过 64 个字符") String externalId,
        @NotNull(message = "自动追更开关不能为空") Boolean autoSyncEnabled) {

    public ExternalSource resolvedSource() {
        return source != null ? source : ExternalSource.BANGUMI;
    }
}
