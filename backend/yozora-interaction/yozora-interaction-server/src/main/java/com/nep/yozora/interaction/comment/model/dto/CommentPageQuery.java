package com.nep.yozora.interaction.comment.model.dto;

import java.time.OffsetDateTime;

import org.springframework.format.annotation.DateTimeFormat;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.nep.yozora.common.core.request.PageQuery;
import com.nep.yozora.interaction.comment.constants.CommentConstants;
import com.nep.yozora.interaction.comment.model.enums.CommentStatus;
import com.nep.yozora.interaction.comment.model.enums.CommentTargetType;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 评论治理分页检索参数
 */
@Getter
@Setter
public class CommentPageQuery extends PageQuery {

    @Positive(message = "番剧 ID 必须大于 0")
    private Long animeId;

    private CommentTargetType targetType;

    @Positive(message = "目标 ID 必须大于 0")
    private Long targetId;

    @Positive(message = "主楼评论 ID 必须大于 0")
    private Long rootId;

    @Positive(message = "用户 ID 必须大于 0")
    private Long userId;

    private CommentStatus status;

    @Size(max = CommentConstants.KEYWORD_MAX_LENGTH, message = "关键词长度不能超过 100 个字符")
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
