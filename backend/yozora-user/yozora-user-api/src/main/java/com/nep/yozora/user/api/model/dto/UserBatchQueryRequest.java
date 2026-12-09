package com.nep.yozora.user.api.model.dto;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 跨服务内部批量查询用户请求
 */
public record UserBatchQueryRequest(
        @NotEmpty(message = "用户 ID 列表不能为空")
        @Size(max = 100, message = "单次最多查询 100 个用户")
        List<@NotNull(message = "用户 ID 不能为空") @Positive(message = "用户 ID 必须为正数") Long> userIds) {
}
