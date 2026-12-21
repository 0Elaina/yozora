package com.nep.yozora.anime.sync.model.dto;

import java.util.List;

import com.nep.yozora.anime.common.config.properties.AnimeSyncProperties;
import com.nep.yozora.anime.sync.model.enums.ExternalSource;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 批量导入外部番剧请求（异步任务执行）
 */
public record BatchImportAnimeRequest(
        ExternalSource source,
        @NotEmpty(message = "外部番剧 ID 列表不能为空") @Size(max = AnimeSyncProperties.HARD_MAX_BATCH_SIZE, message = "单次批量导入最多支持 20 部番剧") List<@NotBlank(message = "外部番剧 ID 不能为空") @Size(max = 64, message = "外部番剧 ID 不能超过 64 个字符") String> externalIds,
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
