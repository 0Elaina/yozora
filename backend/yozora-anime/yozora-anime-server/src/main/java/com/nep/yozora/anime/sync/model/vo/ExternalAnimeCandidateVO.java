package com.nep.yozora.anime.sync.model.vo;

import java.time.DayOfWeek;
import java.time.LocalDate;

import com.nep.yozora.anime.sync.provider.model.ExternalAnimeSummary;

import lombok.Builder;

/**
 * 外部源候选番剧视图（标注本站是否已导入及对应本地番剧 ID）
 */
@Builder
public record ExternalAnimeCandidateVO(
        String externalId,
        String title,
        String originalTitle,
        String summary,
        String coverUrl,
        String platform,
        LocalDate releaseDate,
        DayOfWeek broadcastWeekday,
        Integer totalEpisodes,
        Double externalScore,
        String externalUrl,
        boolean imported,
        String localAnimeId) {

    public static ExternalAnimeCandidateVO of(ExternalAnimeSummary summary, Long localAnimeId) {
        return ExternalAnimeCandidateVO.builder()
                .externalId(summary.externalId())
                .title(summary.title())
                .originalTitle(summary.originalTitle())
                .summary(summary.summary())
                .coverUrl(summary.coverUrl())
                .platform(summary.platform())
                .releaseDate(summary.releaseDate())
                .broadcastWeekday(summary.broadcastWeekday())
                .totalEpisodes(summary.totalEpisodes())
                .externalScore(summary.externalScore())
                .externalUrl(summary.externalUrl())
                .imported(localAnimeId != null)
                .localAnimeId(localAnimeId != null ? String.valueOf(localAnimeId) : null)
                .build();
    }
}
