package com.nep.yozora.anime.tag.model.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 管理端新增与编辑标签请求
 */
public record SaveTagRequest(
        @NotBlank(message = "标签名称不能为空")
        @Size(max = 32, message = "标签名称长度不能超过 32 个字符")
        String name,

        Boolean featured,

        @Min(value = 0, message = "排序权重不能小于 0")
        @Max(value = 99999, message = "排序权重不能超过 99999")
        Integer sortOrder) {
}
