package com.nep.yozora.interaction.watch.model.dto;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 批量删除观看历史请求
 */
public record BatchDeleteWatchHistoriesRequest(
        @NotEmpty(message = "番剧 ID 列表不能为空")
        @Size(max = 100, message = "单次最多删除 100 条观看历史")
        List<@NotNull(message = "番剧 ID 不能为空") @Positive(message = "番剧 ID 必须为正整数") Long> animeIds) {
}
