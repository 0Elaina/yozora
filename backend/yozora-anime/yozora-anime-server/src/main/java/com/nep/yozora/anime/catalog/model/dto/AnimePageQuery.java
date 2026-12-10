package com.nep.yozora.anime.catalog.model.dto;

import com.nep.yozora.anime.catalog.model.enums.AnimeRegion;
import com.nep.yozora.anime.catalog.model.enums.AnimeSeason;
import com.nep.yozora.anime.catalog.model.enums.BroadcastStatus;
import com.nep.yozora.anime.catalog.model.enums.PublishStatus;
import com.nep.yozora.common.core.request.PageQuery;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 番剧后台分页检索参数
 */
@Getter
@Setter
public class AnimePageQuery extends PageQuery {

    @Positive(message = "分类 ID 必须为正整数")
    private Long categoryId;

    private PublishStatus publishStatus;
    private BroadcastStatus broadcastStatus;
    private AnimeRegion region;

    @Min(value = 1900, message = "年份不能早于 1900")
    @Max(value = 2100, message = "年份不能晚于 2100")
    private Integer year;

    private AnimeSeason season;

    @Size(max = 100, message = "关键词长度不能超过 100 个字符")
    private String keyword;
}
