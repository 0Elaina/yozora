package com.nep.yozora.user.model.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * C 端用户更新个人头像请求
 */
public record UpdateAvatarRequest(
        @NotNull(message = "头像文件 ID 不能为空")
        @Positive(message = "头像文件 ID 必须为正数")
        Long avatarFileId) {
}
