package com.nep.yozora.file.api.model.dto;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record FileBatchQueryRequest(
        @NotEmpty(message = "文件 ID 列表不能为空") @Size(max = 100, message = "单次最多查询 100 个文件") List<@NotNull(message = "文件 ID 不能为空") @Positive(message = "文件 ID 必须为正数") Long> fileIds) {

}
