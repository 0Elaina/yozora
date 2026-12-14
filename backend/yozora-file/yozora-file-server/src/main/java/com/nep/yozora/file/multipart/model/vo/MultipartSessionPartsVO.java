package com.nep.yozora.file.multipart.model.vo;

import java.time.OffsetDateTime;
import java.util.List;

import com.nep.yozora.file.common.storage.model.UploadedPartMeta;
import com.nep.yozora.file.multipart.model.entity.FileUploadSession;
import com.nep.yozora.file.multipart.model.enums.UploadSessionStatus;

import lombok.Builder;

/**
 * 分片上传会话进度与已传分片列表视图
 */
@Builder
public record MultipartSessionPartsVO(
        String sessionId,
        UploadSessionStatus status,
        String originalName,
        String contentType,
        Long fileSize,
        Integer partSize,
        Integer totalParts,
        OffsetDateTime expiresAt,
        List<UploadedPartVO> uploadedParts) {

    public static MultipartSessionPartsVO of(FileUploadSession session, List<UploadedPartMeta> parts) {
        List<UploadedPartVO> uploaded = parts == null
                ? List.of()
                : parts.stream().map(UploadedPartVO::of).toList();
        return builder()
                .sessionId(String.valueOf(session.getId()))
                .status(session.getStatus())
                .originalName(session.getOriginalName())
                .contentType(session.getContentType())
                .fileSize(session.getFileSize())
                .partSize(session.getPartSize())
                .totalParts(session.getTotalParts())
                .expiresAt(session.getExpiresAt())
                .uploadedParts(uploaded)
                .build();
    }
}
