package com.nep.yozora.anime.category.model.dto;

import com.nep.yozora.anime.category.model.enums.CategoryStatus;

import jakarta.validation.constraints.NotNull;

/**
 * 管理端更新单个分类状态请求
 */
public record UpdateCategoryStatusRequest(
        @NotNull(message = "分类状态不能为空")
        CategoryStatus status) {
}
