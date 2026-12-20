package com.nep.yozora.interaction.comment.model.vo;

import java.time.OffsetDateTime;

import com.nep.yozora.interaction.comment.model.entity.Comment;
import com.nep.yozora.user.api.model.dto.UserSummaryDTO;

import lombok.Builder;

/**
 * C 端楼中楼子回复展示视图
 */
@Builder
public record CommentReplyVO(
        String id,
        String rootId,
        String parentId,
        String content,
        int likeCount,
        boolean liked,
        boolean mine,
        String authorNickname,
        String authorAvatarUrl,
        String replyToNickname,
        OffsetDateTime createdAt) {

    public static CommentReplyVO of(
            Comment reply,
            UserSummaryDTO author,
            UserSummaryDTO replyToUser,
            boolean liked,
            Long currentUserId) {
        boolean replyToChild = reply.getParentId() != null && !reply.getParentId().equals(reply.getRootId());
        return CommentReplyVO.builder()
                .id(String.valueOf(reply.getId()))
                .rootId(String.valueOf(reply.getRootId()))
                .parentId(String.valueOf(reply.getParentId()))
                .content(reply.getContent())
                .likeCount(reply.getLikeCount() != null ? reply.getLikeCount() : 0)
                .liked(liked)
                .mine(currentUserId != null && currentUserId.equals(reply.getUserId()))
                .authorNickname(author != null ? author.nickname() : null)
                .authorAvatarUrl(author != null ? author.avatarUrl() : null)
                .replyToNickname(replyToChild && replyToUser != null ? replyToUser.nickname() : null)
                .createdAt(reply.getCreatedAt())
                .build();
    }
}
