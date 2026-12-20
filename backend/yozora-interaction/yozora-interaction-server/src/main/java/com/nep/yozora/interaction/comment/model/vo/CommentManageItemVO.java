package com.nep.yozora.interaction.comment.model.vo;

import java.time.OffsetDateTime;

import com.nep.yozora.anime.api.model.dto.AnimeInternalSummaryDTO;
import com.nep.yozora.anime.api.model.dto.EpisodeInternalSummaryDTO;
import com.nep.yozora.anime.api.model.enums.EpisodeType;
import com.nep.yozora.interaction.comment.model.entity.Comment;
import com.nep.yozora.interaction.comment.model.enums.CommentStatus;
import com.nep.yozora.interaction.comment.model.enums.CommentTargetType;
import com.nep.yozora.user.api.model.dto.UserSummaryDTO;

import lombok.Builder;

/**
 * 评论治理分页列表项视图
 */
@Builder
public record CommentManageItemVO(
        String id,
        String animeId,
        String animeTitle,
        CommentTargetType targetType,
        String targetId,
        EpisodeType episodeType,
        String episodeNumber,
        String episodeTitle,
        String rootId,
        String parentId,
        String userId,
        String username,
        String nickname,
        String replyToUserId,
        String replyToNickname,
        String content,
        int replyCount,
        int likeCount,
        CommentStatus status,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    public static CommentManageItemVO of(
            Comment comment,
            AnimeInternalSummaryDTO anime,
            EpisodeInternalSummaryDTO episode,
            UserSummaryDTO author,
            UserSummaryDTO replyToUser) {
        boolean isEpisodeTarget = comment.getTargetType() == CommentTargetType.EPISODE;
        return CommentManageItemVO.builder()
                .id(String.valueOf(comment.getId()))
                .animeId(String.valueOf(comment.getAnimeId()))
                .animeTitle(anime != null ? anime.title() : null)
                .targetType(comment.getTargetType())
                .targetId(String.valueOf(comment.getTargetId()))
                .episodeType(isEpisodeTarget && episode != null ? episode.episodeType() : null)
                .episodeNumber(isEpisodeTarget && episode != null ? episode.episodeNumber() : null)
                .episodeTitle(isEpisodeTarget && episode != null ? episode.title() : null)
                .rootId(comment.getRootId() != null ? String.valueOf(comment.getRootId()) : null)
                .parentId(comment.getParentId() != null ? String.valueOf(comment.getParentId()) : null)
                .userId(String.valueOf(comment.getUserId()))
                .username(author != null ? author.username() : null)
                .nickname(author != null ? author.nickname() : null)
                .replyToUserId(comment.getReplyToUserId() != null ? String.valueOf(comment.getReplyToUserId()) : null)
                .replyToNickname(replyToUser != null ? replyToUser.nickname() : null)
                .content(comment.getContent())
                .replyCount(comment.getReplyCount() != null ? comment.getReplyCount() : 0)
                .likeCount(comment.getLikeCount() != null ? comment.getLikeCount() : 0)
                .status(comment.getStatus())
                .createdAt(comment.getCreatedAt())
                .updatedAt(comment.getUpdatedAt())
                .build();
    }
}
