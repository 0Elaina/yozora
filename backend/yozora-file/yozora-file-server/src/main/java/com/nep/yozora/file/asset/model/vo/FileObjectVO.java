package com.nep.yozora.file.asset.model.vo;

import java.time.OffsetDateTime;

import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.file.api.model.enums.FileCategory;
import com.nep.yozora.file.api.model.enums.FileStatus;
import com.nep.yozora.file.api.model.enums.FileVisibility;
import com.nep.yozora.file.asset.model.entity.FileObject;

import lombok.Builder;

@Builder
public record FileObjectVO(
        String id,
        FileCategory category,
        FileVisibility visibility,
        String objectKey,
        String url,
        String originalName,
        String contentType,
        Long fileSize,
        FileStatus status,
        String uploaderId,
        AccountType uploaderType,
        OffsetDateTime boundAt,
        OffsetDateTime createdAt) {

    public static FileObjectVO of(FileObject file, String url) {
        return builder()
                .id(String.valueOf(file.getId()))
                .category(file.getCategory())
                .visibility(file.getVisibility())
                .objectKey(file.getObjectKey())
                .url(url)
                .originalName(file.getOriginalName())
                .contentType(file.getContentType())
                .fileSize(file.getFileSize())
                .status(file.getStatus())
                .uploaderId(String.valueOf(file.getUploaderId()))
                .uploaderType(file.getUploaderType())
                .boundAt(file.getBoundAt())
                .createdAt(file.getCreatedAt())
                .build();
    }

}
