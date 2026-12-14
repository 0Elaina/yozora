package com.nep.yozora.file.api.model.dto;

import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.file.api.model.enums.FileCategory;
import com.nep.yozora.file.api.model.enums.FileVisibility;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * 单个待认领文件的校验与认领项
 */
public record FileClaimItem(
        @NotNull(message = "文件 ID 不能为空") @Positive(message = "文件 ID 必须大于 0") Long fileId,
        FileCategory category,
        FileVisibility visibility,
        Long uploaderId,
        AccountType uploaderType) {

    /**
     * 构造公开资产认领项（按分类校验）
     *
     * @param fileId   文件 ID
     * @param category 期望的文件分类
     * @return 文件认领项
     */
    public static FileClaimItem publicAsset(Long fileId, FileCategory category) {
        return new FileClaimItem(fileId, category, FileVisibility.PUBLIC, null, null);
    }

    /**
     * 构造公开资产认领项（按分类与上传者归属校验）
     *
     * @param fileId       文件 ID
     * @param category     期望的文件分类
     * @param uploaderId   期望的上传者账号 ID
     * @param uploaderType 期望的上传者账号类型
     * @return 文件认领项
     */
    public static FileClaimItem publicAsset(
            Long fileId,
            FileCategory category,
            Long uploaderId,
            AccountType uploaderType) {
        return new FileClaimItem(fileId, category, FileVisibility.PUBLIC, uploaderId, uploaderType);
    }

    /**
     * 构造私有资产认领项（按分类校验）
     *
     * @param fileId   文件 ID
     * @param category 期望的文件分类
     * @return 文件认领项
     */
    public static FileClaimItem privateAsset(Long fileId, FileCategory category) {
        return new FileClaimItem(fileId, category, FileVisibility.PRIVATE, null, null);
    }
}
