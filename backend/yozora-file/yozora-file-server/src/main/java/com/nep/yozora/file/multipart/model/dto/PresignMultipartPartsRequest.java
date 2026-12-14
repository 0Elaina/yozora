package com.nep.yozora.file.multipart.model.dto;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 批量申请分片预签名上传链接请求参数
 */
public record PresignMultipartPartsRequest(
        @NotEmpty(message = "分片编号列表不能为空")
        @Size(max = 200, message = "单次最多申请 200 个分片链接")
        List<@NotNull(message = "分片编号不能为空") @Positive(message = "分片编号必须大于 0") Integer> partNumbers) {
}
