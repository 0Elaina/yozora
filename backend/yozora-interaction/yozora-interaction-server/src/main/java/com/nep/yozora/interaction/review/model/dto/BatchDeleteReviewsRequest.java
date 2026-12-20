package com.nep.yozora.interaction.review.model.dto;

import java.util.List;

import com.nep.yozora.interaction.review.constants.ReviewConstants;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 批量逻辑删除评价请求参数
 */
public record BatchDeleteReviewsRequest(
        @NotEmpty(message = "评价 ID 列表不能为空")
        @Size(max = ReviewConstants.BATCH_MAX_SIZE, message = "单次最多删除 100 条评价")
        List<@NotNull(message = "评价 ID 不能为空") @Positive(message = "评价 ID 必须为正整数") Long> reviewIds) {
}
