package com.nep.yozora.search.anime.support;

import java.util.List;

/**
 * 当前 ES 番剧别名索引实时状态快照
 */
public record AnimeIndexSnapshot(
        String alias,
        List<String> activeIndices,
        long documentCount) {
}
