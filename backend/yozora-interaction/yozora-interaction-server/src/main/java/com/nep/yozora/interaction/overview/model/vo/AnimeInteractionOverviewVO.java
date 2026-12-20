package com.nep.yozora.interaction.overview.model.vo;

import java.math.BigDecimal;

import com.nep.yozora.interaction.review.model.vo.MyReviewSummaryVO;

import lombok.Builder;

@Builder
public record AnimeInteractionOverviewVO(
        String animeId,
        int favoriteCount,
        int danmakuCount,
        int ratingCount,
        BigDecimal averageScore,
        int commentCount,
        Boolean favorited,
        LastWatchedVO lastWatched,
        MyReviewSummaryVO myReview) {

}
