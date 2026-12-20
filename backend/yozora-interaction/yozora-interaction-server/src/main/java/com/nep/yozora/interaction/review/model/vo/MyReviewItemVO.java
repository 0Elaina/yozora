package com.nep.yozora.interaction.review.model.vo;

import java.time.OffsetDateTime;

import com.nep.yozora.anime.api.model.dto.AnimeInternalSummaryDTO;
import com.nep.yozora.anime.api.model.enums.AnimeSeason;
import com.nep.yozora.anime.api.model.enums.BroadcastStatus;
import com.nep.yozora.interaction.review.model.entity.AnimeReview;
import com.nep.yozora.interaction.review.model.enums.ReviewStatus;

import lombok.Builder;

/**
 * 个人中心「我的评价」分页列表项视图
 */
@Builder
public record MyReviewItemVO(
        String id,
        String animeId,
        String title,
        String originalTitle,
        String coverUrl,
        Integer releaseYear,
        AnimeSeason releaseSeason,
        BroadcastStatus broadcastStatus,
        boolean animeAvailable,
        int score,
        String content,
        int likeCount,
        ReviewStatus status,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    public static MyReviewItemVO of(AnimeReview review, AnimeInternalSummaryDTO anime) {
        return MyReviewItemVO.builder()
                .id(String.valueOf(review.getId()))
                .animeId(String.valueOf(review.getAnimeId()))
                .title(anime != null ? anime.title() : null)
                .originalTitle(anime != null ? anime.originalTitle() : null)
                .coverUrl(anime != null ? anime.coverUrl() : null)
                .releaseYear(anime != null ? anime.releaseYear() : null)
                .releaseSeason(anime != null ? anime.releaseSeason() : null)
                .broadcastStatus(anime != null ? anime.broadcastStatus() : null)
                .animeAvailable(anime != null && anime.available())
                .score(review.getScore())
                .content(review.getContent())
                .likeCount(review.getLikeCount() != null ? review.getLikeCount() : 0)
                .status(review.getStatus())
                .createdAt(review.getCreatedAt())
                .updatedAt(review.getUpdatedAt())
                .build();
    }
}
