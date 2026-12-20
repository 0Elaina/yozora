package com.nep.yozora.interaction.danmaku.model.dto;

import java.util.List;

import com.nep.yozora.interaction.danmaku.constants.DanmakuConstants;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 批量逻辑删除弹幕请求参数
 */
public record BatchDeleteDanmakusRequest(
        @NotEmpty(message = "弹幕 ID 列表不能为空")
        @Size(max = DanmakuConstants.BATCH_MAX_SIZE, message = "单次最多删除 100 条弹幕")
        List<@NotNull(message = "弹幕 ID 不能为空") @Positive(message = "弹幕 ID 必须为正整数") Long> danmakuIds) {
}
