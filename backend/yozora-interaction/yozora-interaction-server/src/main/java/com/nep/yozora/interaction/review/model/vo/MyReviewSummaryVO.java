package com.nep.yozora.interaction.review.model.vo;

import java.time.OffsetDateTime;

import com.nep.yozora.interaction.review.model.entity.AnimeReview;
import com.nep.yozora.interaction.review.model.enums.ReviewStatus;

import lombok.Builder;

/**
 * 当前用户番剧评价摘要视图（用于发表/修改响应与详情页互动概览）
 */
@Builder
public record MyReviewSummaryVO(
        String id,
        String animeId,
        int score,
        String content,
        int likeCount,
        ReviewStatus status,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    public static MyReviewSummaryVO of(AnimeReview review) {
        return MyReviewSummaryVO.builder()
                .id(String.valueOf(review.getId()))
                .animeId(String.valueOf(review.getAnimeId()))
                .score(review.getScore())
                .content(review.getContent())
                .likeCount(review.getLikeCount() != null ? review.getLikeCount() : 0)
                .status(review.getStatus())
                .createdAt(review.getCreatedAt())
                .updatedAt(review.getUpdatedAt())
                .build();
    }
}
