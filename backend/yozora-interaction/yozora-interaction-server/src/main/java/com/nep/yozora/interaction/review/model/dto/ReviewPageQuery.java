package com.nep.yozora.interaction.review.model.dto;

import java.time.OffsetDateTime;

import org.springframework.format.annotation.DateTimeFormat;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.nep.yozora.common.core.request.PageQuery;
import com.nep.yozora.interaction.review.constants.ReviewConstants;
import com.nep.yozora.interaction.review.model.enums.ReviewStatus;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 评价治理分页检索参数
 */
@Getter
@Setter
public class ReviewPageQuery extends PageQuery {

    @Positive(message = "番剧 ID 必须大于 0")
    private Long animeId;

    @Positive(message = "用户 ID 必须大于 0")
    private Long userId;

    private ReviewStatus status;

    private Boolean hasContent;

    @Size(max = ReviewConstants.KEYWORD_MAX_LENGTH, message = "关键词长度不能超过 100 个字符")
    private String keyword;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private OffsetDateTime createdFrom;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private OffsetDateTime createdTo;

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "状态筛选仅支持 NORMAL 或 BLOCKED")
    public boolean isStatusValid() {
        return status == null || status.isModerable();
    }

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "开始时间不能晚于结束时间")
    public boolean isCreatedRangeValid() {
        return createdFrom == null || createdTo == null || !createdFrom.isAfter(createdTo);
    }
}
