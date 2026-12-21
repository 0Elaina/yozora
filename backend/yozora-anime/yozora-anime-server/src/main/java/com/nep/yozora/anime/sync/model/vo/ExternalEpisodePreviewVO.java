package com.nep.yozora.anime.sync.model.vo;

import java.time.LocalDate;

import com.nep.yozora.anime.api.model.enums.EpisodeType;
import com.nep.yozora.anime.sync.provider.model.ExternalEpisodeDetail;

import lombok.Builder;

/**
 * 外部源单集预览视图
 */
@Builder
public record ExternalEpisodePreviewVO(
        String externalEpisodeId,
        EpisodeType episodeType,
        String episodeNumber,
        String title,
        String originalTitle,
        LocalDate airDate,
        int sortOrder) {

    public static ExternalEpisodePreviewVO of(ExternalEpisodeDetail detail) {
        return ExternalEpisodePreviewVO.builder()
                .externalEpisodeId(detail.externalEpisodeId())
                .episodeType(detail.episodeType())
                .episodeNumber(detail.episodeNumber())
                .title(detail.title())
                .originalTitle(detail.originalTitle())
                .airDate(detail.airDate())
                .sortOrder(detail.sortOrder())
                .build();
    }
}
