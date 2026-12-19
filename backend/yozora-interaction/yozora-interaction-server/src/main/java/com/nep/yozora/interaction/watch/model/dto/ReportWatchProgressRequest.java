package com.nep.yozora.interaction.watch.model.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * 上报分集播放进度请求
 */
public record ReportWatchProgressRequest(
        @NotNull(message = "播放进度不能为空")
        @Min(value = 0, message = "播放进度不能小于 0 秒")
        Integer progressSeconds) {
}
