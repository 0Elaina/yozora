package com.nep.yozora.file.multipart.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 初始化分片上传会话请求参数
 */
public record InitMultipartUploadRequest(
        @NotBlank(message = "原始文件名不能为空") @Size(max = 255, message = "原始文件名长度不能超过 255 个字符") String originalName,
        @Size(max = 128, message = "文件 MIME 类型长度不能超过 128 个字符") String contentType,
        @NotNull(message = "文件大小不能为空") @Positive(message = "文件大小必须大于 0") Long fileSize) {
}
