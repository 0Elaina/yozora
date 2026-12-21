package com.nep.yozora.interaction.api.model.dto;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 内部批量查询番剧互动统计请求
 *
 * @param animeIds 番剧 ID 列表，单次最多 200 条
 */
public record AnimeStatsBatchQueryRequest(
        @NotEmpty(message = "番剧 ID 列表不能为空")
        @Size(max = 200, message = "单次最多查询 200 条番剧统计")
        List<@NotNull(message = "番剧 ID 不能为空") @Positive(message = "番剧 ID 必须大于 0") Long> animeIds) {
}
