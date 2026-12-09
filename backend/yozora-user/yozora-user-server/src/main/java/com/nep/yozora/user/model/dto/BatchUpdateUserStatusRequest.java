package com.nep.yozora.user.model.dto;

import java.util.List;

import com.nep.yozora.user.api.model.enums.AccountStatus;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record BatchUpdateUserStatusRequest(
        @NotEmpty(message = "用户 ID 列表不能为空") @Size(max = 100, message = "单次最多操作 100 个用户") List<@NotNull(message = "用户 ID 不能为空") @Positive(message = "用户 ID 必须为正整数") Long> userIds,
        @NotNull(message = "用户状态不能为空") AccountStatus status) {

}
