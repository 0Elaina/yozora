package com.nep.yozora.anime.episode.model.dto;

import com.nep.yozora.anime.episode.constants.EpisodeConstants;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * 分集排序项
 */
public record EpisodeSortOrderItem(
        @NotNull(message = "分集 ID 不能为空")
        @Positive(message = "分集 ID 必须为正整数")
        Long episodeId,

        @NotNull(message = "排序权重不能为空")
        @Min(value = EpisodeConstants.MIN_SORT_ORDER, message = "排序权重不能小于 0")
        @Max(value = EpisodeConstants.MAX_SORT_ORDER, message = "排序权重不能超过 99999")
        Integer sortOrder) {
}
