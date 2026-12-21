package com.nep.yozora.anime.sync.model.vo;

import com.nep.yozora.anime.sync.model.enums.ExternalSource;

import lombok.Builder;

/**
 * 单部番剧导入或同步刷新结果视图
 */
@Builder
public record AnimeSyncResultVO(
        String animeId,
        ExternalSource source,
        String externalId,
        String title,
        boolean created,
        int episodesAdded,
        int episodesUpdated,
        boolean coverImported,
        String warning) {
}
