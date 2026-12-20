package com.nep.yozora.interaction.review.model.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.nep.yozora.interaction.review.model.enums.ReviewStatus;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

/**
 * 更新单条评价治理状态请求参数
 */
public record UpdateReviewStatusRequest(
        @NotNull(message = "目标状态不能为空")
        ReviewStatus status) {

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "目标状态仅支持 NORMAL 或 BLOCKED")
    public boolean isTargetStatusModerable() {
        return status == null || status.isModerable();
    }
}
