package com.nep.yozora.search.anime.model.vo;

import java.util.List;

import com.nep.yozora.search.anime.model.dto.ReindexTaskState;

/**
 * 番剧搜索索引实时状态与最近全量重建进度视图
 */
public record SearchIndexStatusVO(
        String alias,
        List<String> activeIndices,
        long documentCount,
        ReindexTaskState lastReindex) {
}
