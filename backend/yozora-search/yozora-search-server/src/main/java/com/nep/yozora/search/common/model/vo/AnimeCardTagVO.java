package com.nep.yozora.search.common.model.vo;

import com.nep.yozora.search.common.model.doc.AnimeEsTag;

/**
 * 番剧卡片标签简要视图（跨搜索与排行榜复用）
 */
public record AnimeCardTagVO(
        String id,
        String name) {

    public static AnimeCardTagVO of(AnimeEsTag tag) {
        return new AnimeCardTagVO(
                tag.id() != null ? String.valueOf(tag.id()) : null,
                tag.name());
    }
}
