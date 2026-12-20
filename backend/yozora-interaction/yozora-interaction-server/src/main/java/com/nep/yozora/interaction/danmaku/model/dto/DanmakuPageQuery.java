package com.nep.yozora.interaction.danmaku.model.dto;

import java.time.OffsetDateTime;

import org.springframework.format.annotation.DateTimeFormat;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.nep.yozora.common.core.request.PageQuery;
import com.nep.yozora.interaction.danmaku.constants.DanmakuConstants;
import com.nep.yozora.interaction.danmaku.model.enums.DanmakuStatus;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 弹幕治理分页检索参数
 */
@Getter
@Setter
public class DanmakuPageQuery extends PageQuery {

    @Positive(message = "番剧 ID 必须大于 0")
    private Long animeId;

    @Positive(message = "分集 ID 必须大于 0")
    private Long episodeId;

    @Positive(message = "用户 ID 必须大于 0")
    private Long userId;

    private DanmakuStatus status;

    @Size(max = DanmakuConstants.CONTENT_MAX_LENGTH, message = "关键词长度不能超过 100 个字符")
    private String keyword;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private OffsetDateTime createdFrom;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private OffsetDateTime createdTo;

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "状态筛选仅支持 NORMAL 或 HIDDEN")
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
