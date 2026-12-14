package com.nep.yozora.file.asset.model.vo;

import java.time.OffsetDateTime;
import java.util.Map;

import org.springframework.http.HttpMethod;

import com.nep.yozora.file.common.storage.model.PresignedUploadResult;

import lombok.Builder;

@Builder
public record PresignUploadVO(
        String fileId,
        String uploadUrl,
        String method,
        Map<String, String> headers,
        OffsetDateTime expiresAt) {

    public static PresignUploadVO of(Long fileId, PresignedUploadResult result) {
        return builder()
                .fileId(String.valueOf(fileId))
                .uploadUrl(result.uploadUrl())
                .method(HttpMethod.PUT.name())
                .headers(result.headers())
                .expiresAt(result.expiresAt())
                .build();
    }

}
