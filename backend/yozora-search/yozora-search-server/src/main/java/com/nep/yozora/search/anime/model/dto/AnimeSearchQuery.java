package com.nep.yozora.search.anime.model.dto;

import java.util.List;

import com.nep.yozora.anime.api.model.enums.AnimeRegion;
import com.nep.yozora.anime.api.model.enums.AnimeSeason;
import com.nep.yozora.anime.api.model.enums.BroadcastStatus;
import com.nep.yozora.common.core.request.PageQuery;
import com.nep.yozora.search.anime.model.enums.AnimeSearchSortBy;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * C 端番剧全文搜索与多维筛选查询参数
 */
@Getter
@Setter
public class AnimeSearchQuery extends PageQuery {

    @Size(max = 100, message = "搜索关键词长度不能超过 100 字符")
    private String keyword;

    @Positive(message = "分类 ID 必须大于 0")
    private Long categoryId;

    @Size(max = 10, message = "单次最多按 10 个标签筛选")
    private List<@NotNull(message = "标签 ID 不能为空") @Positive(message = "标签 ID 必须大于 0") Long> tagIds;

    @Min(value = 1900, message = "年份不能早于 1900")
    @Max(value = 2100, message = "年份不能晚于 2100")
    private Integer year;

    private AnimeSeason season;

    private AnimeRegion region;

    private BroadcastStatus broadcastStatus;

    private AnimeSearchSortBy sort;
}
