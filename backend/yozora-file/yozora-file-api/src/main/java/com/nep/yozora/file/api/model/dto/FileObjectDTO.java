package com.nep.yozora.file.api.model.dto;

import java.time.OffsetDateTime;

import org.springframework.util.StringUtils;

import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.file.api.model.enums.FileCategory;
import com.nep.yozora.file.api.model.enums.FileStatus;
import com.nep.yozora.file.api.model.enums.FileVisibility;

import lombok.Builder;

@Builder
public record FileObjectDTO(
        Long id,
        FileCategory category,
        FileVisibility visibility,
        String objectKey,
        String url,
        String originalName,
        String contentType,
        Long fileSize,
        FileStatus status,
        Long uploaderId,
        AccountType uploaderType,
        OffsetDateTime createdAt) {

    public boolean isAvailable() {
        return status == FileStatus.AVAILABLE;
    }

    public boolean isOwnedBy(Long accountId, AccountType accountType) {
        return accountId != null
                && accountType != null
                && accountId.equals(uploaderId)
                && accountType.equals(uploaderType);
    }

    public boolean isImage() {
        return isTargetCategory(FileCategory.IMAGE);
    }

    public boolean isTargetCategory(FileCategory targetCategory) {
        return category == targetCategory;
    }

    public boolean isAvailablePublicAsset(FileCategory targetCategory) {
        return isAvailable() &&
                isTargetCategory(targetCategory) &&
                visibility == FileVisibility.PUBLIC &&
                StringUtils.hasText(objectKey) &&
                StringUtils.hasText(url);
    }
}
