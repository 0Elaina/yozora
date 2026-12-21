package com.nep.yozora.anime.api.model.dto;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import com.nep.yozora.anime.api.model.enums.AnimeRegion;
import com.nep.yozora.anime.api.model.enums.AnimeSeason;
import com.nep.yozora.anime.api.model.enums.BroadcastStatus;

import lombok.Builder;

/**
 * 面向搜索与榜单同步的已上架番剧权威文档快照
 */
@Builder
public record AnimeIndexDocumentDTO(
        Long id,
        String title,
        String originalTitle,
        List<String> aliases,
        String summary,
        String coverObjectKey,
        AnimeCategoryBriefDTO category,
        List<AnimeTagBriefDTO> tags,
        String studio,
        AnimeRegion region,
        LocalDate releaseDate,
        Integer releaseYear,
        AnimeSeason releaseSeason,
        DayOfWeek broadcastWeekday,
        Integer totalEpisodes,
        Integer publishedEpisodeCount,
        BroadcastStatus broadcastStatus,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {
}
