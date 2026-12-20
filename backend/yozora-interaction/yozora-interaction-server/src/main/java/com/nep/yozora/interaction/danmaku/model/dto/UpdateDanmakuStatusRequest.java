package com.nep.yozora.interaction.danmaku.model.dto;

import com.nep.yozora.interaction.danmaku.model.enums.DanmakuStatus;

import jakarta.validation.constraints.NotNull;

/**
 * 更新单条弹幕治理状态请求参数
 */
public record UpdateDanmakuStatusRequest(
        @NotNull(message = "目标状态不能为空")
        DanmakuStatus status) {
}
