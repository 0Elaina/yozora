package com.nep.yozora.anime.sync.provider.model;

import java.util.List;

/**
 * 外部数据源分页搜索结果
 */
public record ExternalSearchResult(
        List<ExternalAnimeSummary> items,
        long total) {
}
