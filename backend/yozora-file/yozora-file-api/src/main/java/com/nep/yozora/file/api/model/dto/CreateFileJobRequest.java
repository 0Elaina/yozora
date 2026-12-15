package com.nep.yozora.file.api.model.dto;

import com.nep.yozora.file.api.model.enums.FileJobType;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 内部创建文件处理任务请求
 */
public record CreateFileJobRequest(
        @NotNull(message = "源文件 ID 不能为空")
        @Positive(message = "源文件 ID 必须为正数")
        Long sourceFileId,
        @NotNull(message = "处理任务类型不能为空")
        FileJobType jobType,
        @Size(max = 128, message = "幂等键长度不能超过 128 个字符")
        String idempotencyKey) {
}
