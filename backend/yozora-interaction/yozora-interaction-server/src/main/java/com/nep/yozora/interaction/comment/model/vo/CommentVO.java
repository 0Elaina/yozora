package com.nep.yozora.interaction.comment.model.vo;

import java.time.OffsetDateTime;
import java.util.List;

import com.nep.yozora.interaction.comment.model.entity.Comment;
import com.nep.yozora.interaction.comment.model.enums.CommentTargetType;
import com.nep.yozora.user.api.model.dto.UserSummaryDTO;

import lombok.Builder;

/**
 * C 端主楼评论展示视图（附带前 N 条预览子回复）
 */
@Builder
public record CommentVO(
        String id,
        String animeId,
        CommentTargetType targetType,
        String targetId,
        String content,
        int replyCount,
        int likeCount,
        boolean liked,
        boolean mine,
        String authorNickname,
        String authorAvatarUrl,
        List<CommentReplyVO> previewReplies,
        OffsetDateTime createdAt) {

    public static CommentVO of(
            Comment comment,
            UserSummaryDTO author,
            boolean liked,
            Long currentUserId,
            List<CommentReplyVO> previewReplies) {
        return CommentVO.builder()
                .id(String.valueOf(comment.getId()))
                .animeId(String.valueOf(comment.getAnimeId()))
                .targetType(comment.getTargetType())
                .targetId(String.valueOf(comment.getTargetId()))
                .content(comment.getContent())
                .replyCount(comment.getReplyCount() != null ? comment.getReplyCount() : 0)
                .likeCount(comment.getLikeCount() != null ? comment.getLikeCount() : 0)
                .liked(liked)
                .mine(currentUserId != null && currentUserId.equals(comment.getUserId()))
                .authorNickname(author != null ? author.nickname() : null)
                .authorAvatarUrl(author != null ? author.avatarUrl() : null)
                .previewReplies(previewReplies != null ? previewReplies : List.of())
                .createdAt(comment.getCreatedAt())
                .build();
    }
}
