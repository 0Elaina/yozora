package com.nep.yozora.file.api.model.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 内部批量原子认领文件请求参数
 */
public record FileBatchClaimRequest(
        @NotEmpty(message = "待认领文件列表不能为空")
        @Size(max = 100, message = "单次最多认领 100 个文件")
        @Valid
        List<@NotNull(message = "认领文件项不能为空") FileClaimItem> items) {
}
