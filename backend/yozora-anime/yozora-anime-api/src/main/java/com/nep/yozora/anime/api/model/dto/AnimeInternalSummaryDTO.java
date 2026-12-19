package com.nep.yozora.anime.api.model.dto;

import com.nep.yozora.anime.api.model.enums.AnimeSeason;
import com.nep.yozora.anime.api.model.enums.BroadcastStatus;

import lombok.Builder;

/**
 * 跨服务内部番剧基础摘要 DTO
 */
@Builder
public record AnimeInternalSummaryDTO(
        Long id,
        String title,
        String originalTitle,
        String coverUrl,
        Integer releaseYear,
        AnimeSeason releaseSeason,
        Integer totalEpisodes,
        int publishedEpisodeCount,
        BroadcastStatus broadcastStatus,
        boolean available) {
}
