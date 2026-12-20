package com.nep.yozora.interaction.review.model.vo;

import java.time.OffsetDateTime;

import com.nep.yozora.anime.api.model.dto.AnimeInternalSummaryDTO;
import com.nep.yozora.interaction.review.model.entity.AnimeReview;
import com.nep.yozora.interaction.review.model.enums.ReviewStatus;
import com.nep.yozora.user.api.model.dto.UserSummaryDTO;

import lombok.Builder;

/**
 * 评价治理分页列表项视图
 */
@Builder
public record ReviewManageItemVO(
        String id,
        String animeId,
        String animeTitle,
        String userId,
        String username,
        String nickname,
        int score,
        String content,
        int likeCount,
        ReviewStatus status,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    public static ReviewManageItemVO of(
            AnimeReview review,
            AnimeInternalSummaryDTO anime,
            UserSummaryDTO user) {
        return ReviewManageItemVO.builder()
                .id(String.valueOf(review.getId()))
                .animeId(String.valueOf(review.getAnimeId()))
                .animeTitle(anime != null ? anime.title() : null)
                .userId(String.valueOf(review.getUserId()))
                .username(user != null ? user.username() : null)
                .nickname(user != null ? user.nickname() : null)
                .score(review.getScore())
                .content(review.getContent())
                .likeCount(review.getLikeCount() != null ? review.getLikeCount() : 0)
                .status(review.getStatus())
                .createdAt(review.getCreatedAt())
                .updatedAt(review.getUpdatedAt())
                .build();
    }
}
