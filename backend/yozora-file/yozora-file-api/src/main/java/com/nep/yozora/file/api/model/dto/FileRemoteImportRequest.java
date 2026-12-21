package com.nep.yozora.file.api.model.dto;

import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.file.api.model.enums.FileCategory;
import com.nep.yozora.file.api.model.enums.FileVisibility;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 内部远程 URL 转存文件请求
 */
public record FileRemoteImportRequest(
        @NotBlank(message = "远程文件地址不能为空") @Size(max = 1024, message = "远程文件地址不能超过 1024 个字符") String url,
        @NotNull(message = "文件分类不能为空") FileCategory category,
        @NotNull(message = "文件可见性不能为空") FileVisibility visibility,
        @NotNull(message = "上传者 ID 不能为空") @Min(value = 0, message = "上传者 ID 不能小于 0") Long uploaderId,
        @NotNull(message = "上传者账号类型不能为空") AccountType uploaderType,
        @Size(max = 255, message = "原始文件名不能超过 255 个字符") String originalName) {
}
