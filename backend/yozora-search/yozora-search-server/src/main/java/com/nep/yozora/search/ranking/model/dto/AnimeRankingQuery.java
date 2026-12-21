package com.nep.yozora.search.ranking.model.dto;

import com.nep.yozora.search.config.properties.SearchRankingProperties;
import com.nep.yozora.search.ranking.model.enums.AnimeRankingType;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;

/**
 * C 端多维度番剧排行榜查询参数
 */
@Getter
@Setter
public class AnimeRankingQuery {

    private AnimeRankingType type;

    @Positive(message = "分类 ID 必须大于 0")
    private Long categoryId;

    @Min(value = SearchRankingProperties.MIN_LIMIT, message = "榜单条数不能小于 1")
    @Max(value = SearchRankingProperties.MAX_LIMIT, message = "榜单条数不能超过 100")
    private Integer limit;

    public AnimeRankingType resolvedType() {
        return type != null ? type : AnimeRankingType.HOT;
    }
}
