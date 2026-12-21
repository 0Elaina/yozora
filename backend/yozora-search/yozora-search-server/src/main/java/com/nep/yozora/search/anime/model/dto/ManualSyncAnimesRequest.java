package com.nep.yozora.search.anime.model.dto;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 管理端手动批量同步指定番剧索引请求
 */
public record ManualSyncAnimesRequest(
        @NotEmpty(message = "番剧 ID 列表不能为空")
        @Size(max = 100, message = "单次最多同步 100 部番剧")
        List<@NotNull(message = "番剧 ID 不能为空") @Positive(message = "番剧 ID 必须大于 0") Long> animeIds) {
}
