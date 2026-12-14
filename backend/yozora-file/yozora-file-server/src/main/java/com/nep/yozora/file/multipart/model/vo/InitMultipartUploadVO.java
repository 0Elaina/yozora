package com.nep.yozora.file.multipart.model.vo;

import java.time.OffsetDateTime;

import com.nep.yozora.file.multipart.model.entity.FileUploadSession;

import lombok.Builder;

/**
 * 初始化分片上传会话响应视图
 */
@Builder
public record InitMultipartUploadVO(
        String sessionId,
        Integer partSize,
        Integer totalParts,
        OffsetDateTime expiresAt) {

    public static InitMultipartUploadVO of(FileUploadSession session) {
        return builder()
                .sessionId(String.valueOf(session.getId()))
                .partSize(session.getPartSize())
                .totalParts(session.getTotalParts())
                .expiresAt(session.getExpiresAt())
                .build();
    }
}
