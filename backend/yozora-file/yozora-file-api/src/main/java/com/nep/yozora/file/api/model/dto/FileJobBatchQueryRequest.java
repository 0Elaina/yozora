package com.nep.yozora.file.api.model.dto;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 内部批量查询文件处理任务请求
 */
public record FileJobBatchQueryRequest(
        @NotEmpty(message = "任务 ID 列表不能为空")
        @Size(max = 200, message = "单次最多查询 200 个任务")
        List<@NotNull(message = "任务 ID 不能为空") @Positive(message = "任务 ID 必须为正数") Long> jobIds) {
}
