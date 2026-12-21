package com.nep.yozora.search.anime.model.doc;

import lombok.Builder;

/**
 * 番剧 ES 文档互动统计局部更新载荷
 */
@Builder
public record AnimeEsStatsPatch(
        int favoriteCount,
        int danmakuCount,
        int ratingCount,
        long ratingSum,
        double averageScore,
        int commentCount,
        double hotScore) {
}
