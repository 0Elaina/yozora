package com.nep.yozora.anime.tag.model.dto;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 管理端批量删除标签请求
 */
public record BatchDeleteTagsRequest(
        @NotEmpty(message = "标签 ID 列表不能为空")
        @Size(max = 100, message = "单次最多删除 100 个标签")
        List<@NotNull(message = "标签 ID 不能为空") @Positive(message = "标签 ID 必须为正整数") Long> tagIds) {
}
