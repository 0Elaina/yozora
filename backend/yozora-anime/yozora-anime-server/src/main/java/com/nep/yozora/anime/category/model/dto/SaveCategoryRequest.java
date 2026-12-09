package com.nep.yozora.anime.category.model.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 管理端新增与编辑分类请求
 */
public record SaveCategoryRequest(
        @NotBlank(message = "分类编码不能为空")
        @Size(max = 32, message = "分类编码长度不能超过 32 个字符")
        @Pattern(regexp = "^[a-z0-9]+(?:-[a-z0-9]+)*$", message = "分类编码仅支持小写字母、数字和连字符")
        String code,

        @NotBlank(message = "分类名称不能为空")
        @Size(max = 32, message = "分类名称长度不能超过 32 个字符")
        String name,

        @Min(value = 0, message = "排序权重不能小于 0")
        @Max(value = 99999, message = "排序权重不能超过 99999")
        Integer sortOrder) {
}
