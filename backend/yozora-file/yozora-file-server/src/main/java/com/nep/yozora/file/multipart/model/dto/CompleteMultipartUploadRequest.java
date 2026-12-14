package com.nep.yozora.file.multipart.model.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 确认合并分片上传请求参数
 */
public record CompleteMultipartUploadRequest(
        @NotEmpty(message = "已完成分片列表不能为空")
        @Size(max = 10000, message = "分片数量不能超过 10000")
        @Valid
        List<@NotNull(message = "分片项不能为空") CompletedPartItem> parts) {
}
