package com.nep.yozora.user.model.dto;

import com.nep.yozora.user.api.model.enums.AccountStatus;

import jakarta.validation.constraints.NotNull;

/**
 * 管理端更新用户状态请求
 */
public record UpdateUserStatusRequest(
        @NotNull(message = "用户状态不能为空")
        AccountStatus status) {
}
