package com.nep.yozora.interaction.review.model.vo;

import java.time.OffsetDateTime;

import com.nep.yozora.interaction.review.model.entity.AnimeReview;
import com.nep.yozora.user.api.model.dto.UserSummaryDTO;

import lombok.Builder;

/**
 * C 端番剧公开短评列表项视图
 */
@Builder
public record ReviewVO(
        String id,
        String animeId,
        int score,
        String content,
        int likeCount,
        boolean liked,
        boolean mine,
        String authorNickname,
        String authorAvatarUrl,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    public static ReviewVO of(AnimeReview review, UserSummaryDTO author, boolean liked, Long currentUserId) {
        return ReviewVO.builder()
                .id(String.valueOf(review.getId()))
                .animeId(String.valueOf(review.getAnimeId()))
                .score(review.getScore())
                .content(review.getContent())
                .likeCount(review.getLikeCount() != null ? review.getLikeCount() : 0)
                .liked(liked)
                .mine(currentUserId != null && currentUserId.equals(review.getUserId()))
                .authorNickname(author != null ? author.nickname() : null)
                .authorAvatarUrl(author != null ? author.avatarUrl() : null)
                .createdAt(review.getCreatedAt())
                .updatedAt(review.getUpdatedAt())
                .build();
    }
}
