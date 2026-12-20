package com.nep.yozora.interaction.review.model.dto;

import com.nep.yozora.interaction.review.constants.ReviewConstants;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 发表或修改番剧评分与短评请求参数
 */
public record SaveReviewRequest(
        @NotNull(message = "评分不能为空")
        @Min(value = ReviewConstants.SCORE_MIN, message = "评分不能低于 1 分")
        @Max(value = ReviewConstants.SCORE_MAX, message = "评分不能高于 10 分")
        Integer score,

        @Size(max = ReviewConstants.CONTENT_MAX_LENGTH, message = "短评内容长度不能超过 500 个字符")
        @Pattern(regexp = ReviewConstants.CONTENT_NO_ILLEGAL_CTRL_PATTERN, message = "短评内容不能包含非法控制字符")
        String content) {

    public SaveReviewRequest {
        if (content != null) {
            String normalized = content.replace("\r\n", "\n").replace('\r', '\n').strip();
            content = normalized.isEmpty() ? null : normalized;
        }
    }
}
