package com.nep.yozora.anime.episode.mapper.model;

import java.time.LocalDate;

/**
 * 外部同步批量更新分集元数据的专用字段载体（仅包含同步业务负责的字段）
 */
public record EpisodeSyncMetadataItem(
        Long episodeId,
        String title,
        String originalTitle,
        String summary,
        LocalDate airDate) {
}
