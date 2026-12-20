package com.nep.yozora.interaction.comment.model.vo;

import java.time.OffsetDateTime;

import com.nep.yozora.anime.api.model.dto.AnimeInternalSummaryDTO;
import com.nep.yozora.anime.api.model.dto.EpisodeInternalSummaryDTO;
import com.nep.yozora.anime.api.model.enums.EpisodeType;
import com.nep.yozora.interaction.comment.model.entity.Comment;
import com.nep.yozora.interaction.comment.model.enums.CommentStatus;
import com.nep.yozora.interaction.comment.model.enums.CommentTargetType;

import lombok.Builder;

/**
 * 个人中心「我的评论」分页列表项视图
 */
@Builder
public record MyCommentItemVO(
        String id,
        String animeId,
        String animeTitle,
        String coverUrl,
        boolean animeAvailable,
        CommentTargetType targetType,
        String targetId,
        EpisodeType episodeType,
        String episodeNumber,
        String episodeTitle,
        Boolean episodeAvailable,
        String rootId,
        String parentId,
        String content,
        int replyCount,
        int likeCount,
        CommentStatus status,
        OffsetDateTime createdAt) {

    public static MyCommentItemVO of(
            Comment comment,
            AnimeInternalSummaryDTO anime,
            EpisodeInternalSummaryDTO episode) {
        boolean isEpisodeTarget = comment.getTargetType() == CommentTargetType.EPISODE;
        return MyCommentItemVO.builder()
                .id(String.valueOf(comment.getId()))
                .animeId(String.valueOf(comment.getAnimeId()))
                .animeTitle(anime != null ? anime.title() : null)
                .coverUrl(anime != null ? anime.coverUrl() : null)
                .animeAvailable(anime != null && anime.available())
                .targetType(comment.getTargetType())
                .targetId(String.valueOf(comment.getTargetId()))
                .episodeType(isEpisodeTarget && episode != null ? episode.episodeType() : null)
                .episodeNumber(isEpisodeTarget && episode != null ? episode.episodeNumber() : null)
                .episodeTitle(isEpisodeTarget && episode != null ? episode.title() : null)
                .episodeAvailable(isEpisodeTarget ? (episode != null && episode.available()) : null)
                .rootId(comment.getRootId() != null ? String.valueOf(comment.getRootId()) : null)
                .parentId(comment.getParentId() != null ? String.valueOf(comment.getParentId()) : null)
                .content(comment.getContent())
                .replyCount(comment.getReplyCount() != null ? comment.getReplyCount() : 0)
                .likeCount(comment.getLikeCount() != null ? comment.getLikeCount() : 0)
                .status(comment.getStatus())
                .createdAt(comment.getCreatedAt())
                .build();
    }
}
