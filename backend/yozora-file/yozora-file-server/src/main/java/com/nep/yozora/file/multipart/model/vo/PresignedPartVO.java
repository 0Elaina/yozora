package com.nep.yozora.file.multipart.model.vo;

import java.time.OffsetDateTime;

import org.springframework.http.HttpMethod;

import com.nep.yozora.file.common.storage.model.PresignedPartResult;

import lombok.Builder;

/**
 * 单个分片预签名上传链接视图
 */
@Builder
public record PresignedPartVO(
        Integer partNumber,
        String uploadUrl,
        String method,
        OffsetDateTime expiresAt) {

    public static PresignedPartVO of(PresignedPartResult result) {
        return builder()
                .partNumber(result.partNumber())
                .uploadUrl(result.uploadUrl())
                .method(HttpMethod.PUT.name())
                .expiresAt(result.expiresAt())
                .build();
    }
}
