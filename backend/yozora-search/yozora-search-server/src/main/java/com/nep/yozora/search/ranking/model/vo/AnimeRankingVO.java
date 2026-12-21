package com.nep.yozora.search.ranking.model.vo;

import java.time.OffsetDateTime;
import java.util.List;

import com.nep.yozora.search.ranking.model.enums.AnimeRankingType;

/**
 * C 端番剧排行榜响应视图
 */
public record AnimeRankingVO(
        AnimeRankingType type,
        String categoryId,
        OffsetDateTime updatedAt,
        List<AnimeRankingItemVO> items) {
}
