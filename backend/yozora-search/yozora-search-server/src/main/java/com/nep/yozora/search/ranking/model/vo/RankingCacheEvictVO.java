package com.nep.yozora.search.ranking.model.vo;

import java.time.OffsetDateTime;

/**
 * 管理端手动刷新排行榜缓存响应视图
 */
public record RankingCacheEvictVO(
        String cacheVersion,
        OffsetDateTime evictedAt) {
}
