package com.nep.yozora.anime.tag.model.dto;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 管理端批量更新标签推荐标记请求
 */
public record BatchUpdateTagFeaturedRequest(
        @NotEmpty(message = "标签 ID 列表不能为空")
        @Size(max = 100, message = "单次最多操作 100 个标签")
        List<@NotNull(message = "标签 ID 不能为空") @Positive(message = "标签 ID 必须为正整数") Long> tagIds,

        @NotNull(message = "推荐标记不能为空")
        Boolean featured) {
}
