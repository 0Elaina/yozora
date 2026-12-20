package com.nep.yozora.interaction.comment.model.dto;

/**
 * 主楼评论批量回复计数变更增量
 */
public record CommentCountDelta(
        Long commentId,
        int delta) {
}
