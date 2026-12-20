package com.nep.yozora.interaction.danmaku.model.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.nep.yozora.interaction.danmaku.model.enums.DanmakuStatus;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

/**
 * 更新单条弹幕治理状态请求参数
 */
public record UpdateDanmakuStatusRequest(
        @NotNull(message = "目标状态不能为空")
        DanmakuStatus status) {

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "目标状态仅支持 NORMAL 或 HIDDEN")
    public boolean isTargetStatusModerable() {
        return status == null || status.isModerable();
    }
}
