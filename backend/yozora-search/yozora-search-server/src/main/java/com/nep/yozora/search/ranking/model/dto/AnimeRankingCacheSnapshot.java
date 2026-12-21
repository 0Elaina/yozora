package com.nep.yozora.search.ranking.model.dto;

import java.time.OffsetDateTime;
import java.util.List;

import com.nep.yozora.search.common.model.doc.AnimeCardEsDoc;

/**
 * 缓存在 Redis 中的番剧榜单 Top N 原始投影快照（保留 coverObjectKey 相对路径，读取时动态解析）
 */
public record AnimeRankingCacheSnapshot(
        OffsetDateTime updatedAt,
        List<AnimeCardEsDoc> items) {
}
