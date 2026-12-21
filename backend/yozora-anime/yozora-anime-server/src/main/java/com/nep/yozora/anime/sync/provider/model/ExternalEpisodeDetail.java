package com.nep.yozora.anime.sync.provider.model;

import java.time.LocalDate;

import com.nep.yozora.anime.api.model.enums.EpisodeType;

import lombok.Builder;

/**
 * 外部数据源标准化分集详情
 */
@Builder
public record ExternalEpisodeDetail(
        String externalEpisodeId,
        EpisodeType episodeType,
        String episodeNumber,
        String title,
        String originalTitle,
        String summary,
        LocalDate airDate,
        int sortOrder) {
}
