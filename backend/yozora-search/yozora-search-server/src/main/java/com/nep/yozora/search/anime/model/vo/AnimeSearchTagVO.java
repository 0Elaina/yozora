package com.nep.yozora.search.anime.model.vo;

import com.nep.yozora.search.anime.model.doc.AnimeEsTag;

/**
 * 搜索结果番剧标签简要视图
 */
public record AnimeSearchTagVO(
        String id,
        String name) {

    public static AnimeSearchTagVO of(AnimeEsTag tag) {
        return new AnimeSearchTagVO(
                tag.id() != null ? String.valueOf(tag.id()) : null,
                tag.name());
    }
}
