package com.nep.yozora.interaction.danmaku.model.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.nep.yozora.interaction.danmaku.constants.DanmakuConstants;
import com.nep.yozora.interaction.danmaku.model.enums.DanmakuStatus;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 批量更新弹幕治理状态请求参数
 */
public record BatchUpdateDanmakuStatusRequest(
        @NotEmpty(message = "弹幕 ID 列表不能为空")
        @Size(max = DanmakuConstants.BATCH_MAX_SIZE, message = "单次最多操作 100 条弹幕")
        List<@NotNull(message = "弹幕 ID 不能为空") @Positive(message = "弹幕 ID 必须为正整数") Long> danmakuIds,

        @NotNull(message = "目标状态不能为空")
        DanmakuStatus status) {

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "目标状态仅支持 NORMAL 或 HIDDEN")
    public boolean isTargetStatusModerable() {
        return status == null || status.isModerable();
    }
}
