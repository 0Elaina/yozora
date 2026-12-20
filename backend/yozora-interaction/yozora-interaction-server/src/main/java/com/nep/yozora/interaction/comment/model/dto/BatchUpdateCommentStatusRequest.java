package com.nep.yozora.interaction.comment.model.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.nep.yozora.interaction.comment.constants.CommentConstants;
import com.nep.yozora.interaction.comment.model.enums.CommentStatus;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 批量更新评论治理状态请求参数
 */
public record BatchUpdateCommentStatusRequest(
        @NotEmpty(message = "评论 ID 列表不能为空")
        @Size(max = CommentConstants.BATCH_MAX_SIZE, message = "单次最多操作 100 条评论")
        List<@NotNull(message = "评论 ID 不能为空") @Positive(message = "评论 ID 必须为正整数") Long> commentIds,

        @NotNull(message = "目标状态不能为空")
        CommentStatus status) {

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "目标状态仅支持 NORMAL 或 BLOCKED")
    public boolean isTargetStatusModerable() {
        return status == null || status.isModerable();
    }
}
