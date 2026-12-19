package com.nep.yozora.anime.api.model.dto;

import com.nep.yozora.anime.api.model.enums.EpisodeType;

import lombok.Builder;

/**
 * 跨服务内部番剧分集基础摘要 DTO
 */
@Builder
public record EpisodeInternalSummaryDTO(
        Long id,
        Long animeId,
        EpisodeType episodeType,
        String episodeNumber,
        String title,
        Integer durationSeconds,
        boolean available,
        boolean playable) {
}
