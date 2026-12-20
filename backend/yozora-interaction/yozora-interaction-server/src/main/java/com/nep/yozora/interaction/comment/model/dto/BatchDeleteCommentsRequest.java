package com.nep.yozora.interaction.comment.model.dto;

import java.util.List;

import com.nep.yozora.interaction.comment.constants.CommentConstants;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 批量逻辑删除评论请求参数
 */
public record BatchDeleteCommentsRequest(
        @NotEmpty(message = "评论 ID 列表不能为空")
        @Size(max = CommentConstants.BATCH_MAX_SIZE, message = "单次最多删除 100 条评论")
        List<@NotNull(message = "评论 ID 不能为空") @Positive(message = "评论 ID 必须为正整数") Long> commentIds) {
}
