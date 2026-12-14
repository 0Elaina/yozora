package com.nep.yozora.file.multipart.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 单个已完成分片的合并校验项
 */
public record CompletedPartItem(
        @NotNull(message = "分片编号不能为空") @Positive(message = "分片编号必须大于 0") Integer partNumber,
        @NotBlank(message = "分片 ETag 不能为空") @Size(max = 128, message = "分片 ETag 长度不能超过 128 个字符") String etag) {
}
