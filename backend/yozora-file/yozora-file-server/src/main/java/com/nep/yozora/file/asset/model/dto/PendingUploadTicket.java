package com.nep.yozora.file.asset.model.dto;

import java.time.OffsetDateTime;

import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.file.api.model.enums.FileCategory;
import com.nep.yozora.file.api.model.enums.FileVisibility;

/**
 * 单文件预签名直传短期凭证（暂存 Redis 并随预签名 TTL 自动过期，校验转正后再落库 file_objects）
 */
public record PendingUploadTicket(
        Long fileId,
        FileCategory category,
        FileVisibility visibility,
        String bucket,
        String objectKey,
        String originalName,
        String contentType,
        Long declaredSize,
        Long uploaderId,
        AccountType uploaderType,
        OffsetDateTime expiresAt) {
}
