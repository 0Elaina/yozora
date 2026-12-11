package com.nep.yozora.anime.episode.model.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 管理端批量调整分集排序请求
 */
public record ReorderEpisodesRequest(
        @NotEmpty(message = "排序项列表不能为空")
        @Size(max = 200, message = "单次最多调整 200 个分集顺序")
        List<@NotNull(message = "排序项不能为空") @Valid EpisodeSortOrderItem> items) {
}
