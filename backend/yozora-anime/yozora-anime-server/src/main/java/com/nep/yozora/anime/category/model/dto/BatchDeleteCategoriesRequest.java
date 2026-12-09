package com.nep.yozora.anime.category.model.dto;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 管理端批量删除分类请求
 */
public record BatchDeleteCategoriesRequest(
        @NotEmpty(message = "分类 ID 列表不能为空")
        @Size(max = 100, message = "单次最多删除 100 个分类")
        List<@NotNull(message = "分类 ID 不能为空") @Positive(message = "分类 ID 必须为正整数") Long> categoryIds) {
}
