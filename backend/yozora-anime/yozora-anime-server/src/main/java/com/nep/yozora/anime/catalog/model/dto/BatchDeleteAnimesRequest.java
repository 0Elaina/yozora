package com.nep.yozora.anime.catalog.model.dto;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 管理端批量逻辑删除番剧请求
 */
public record BatchDeleteAnimesRequest(
        @NotEmpty(message = "番剧 ID 列表不能为空")
        @Size(max = 100, message = "单次最多删除 100 部番剧")
        List<@NotNull(message = "番剧 ID 不能为空") @Positive(message = "番剧 ID 必须为正整数") Long> animeIds) {
}
