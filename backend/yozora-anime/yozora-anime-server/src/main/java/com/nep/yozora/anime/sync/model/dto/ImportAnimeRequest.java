package com.nep.yozora.anime.sync.model.dto;

import com.nep.yozora.anime.sync.model.enums.ExternalSource;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 单部外部番剧导入请求
 */
public record ImportAnimeRequest(
        ExternalSource source,
        @NotBlank(message = "外部番剧 ID 不能为空") @Size(max = 64, message = "外部番剧 ID 不能超过 64 个字符") String externalId,
        @Positive(message = "分类 ID 必须大于 0") Long categoryId,
        Boolean syncEpisodes,
        Boolean autoCreateTags,
        Boolean autoSyncEnabled) {

    public ExternalSource resolvedSource() {
        return source != null ? source : ExternalSource.BANGUMI;
    }

    public boolean resolvedSyncEpisodes() {
        return syncEpisodes == null || syncEpisodes;
    }

    public boolean resolvedAutoCreateTags() {
        return Boolean.TRUE.equals(autoCreateTags);
    }

    public boolean resolvedAutoSyncEnabled() {
        return autoSyncEnabled == null || autoSyncEnabled;
    }
}
