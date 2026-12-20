package com.nep.yozora.interaction.review.model.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.nep.yozora.interaction.review.constants.ReviewConstants;
import com.nep.yozora.interaction.review.model.enums.ReviewStatus;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 批量更新评价治理状态请求参数
 */
public record BatchUpdateReviewStatusRequest(
        @NotEmpty(message = "评价 ID 列表不能为空")
        @Size(max = ReviewConstants.BATCH_MAX_SIZE, message = "单次最多操作 100 条评价")
        List<@NotNull(message = "评价 ID 不能为空") @Positive(message = "评价 ID 必须为正整数") Long> reviewIds,

        @NotNull(message = "目标状态不能为空")
        ReviewStatus status) {

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "目标状态仅支持 NORMAL 或 BLOCKED")
    public boolean isTargetStatusModerable() {
        return status == null || status.isModerable();
    }
}
