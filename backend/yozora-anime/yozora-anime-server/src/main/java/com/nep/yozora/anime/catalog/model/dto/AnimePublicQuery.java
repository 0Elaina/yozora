package com.nep.yozora.anime.catalog.model.dto;

import java.util.List;

import com.nep.yozora.anime.catalog.model.enums.AnimeRegion;
import com.nep.yozora.anime.catalog.model.enums.AnimeSeason;
import com.nep.yozora.anime.catalog.model.enums.AnimeSortBy;
import com.nep.yozora.anime.catalog.model.enums.BroadcastStatus;
import com.nep.yozora.common.core.request.PageQuery;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * C 端番剧公开筛选分页查询参数
 */
@Getter
@Setter
public class AnimePublicQuery extends PageQuery {

    @Positive(message = "分类 ID 必须为正整数")
    private Long categoryId;

    @Size(max = 10, message = "最多同时按 10 个标签筛选")
    private List<@NotNull(message = "标签 ID 不能为空") @Positive(message = "标签 ID 必须为正整数") Long> tagIds;

    @Min(value = 1900, message = "年份不能早于 1900")
    @Max(value = 2100, message = "年份不能晚于 2100")
    private Integer year;

    private AnimeSeason season;
    private AnimeRegion region;
    private BroadcastStatus broadcastStatus;
    private AnimeSortBy sort;
}
