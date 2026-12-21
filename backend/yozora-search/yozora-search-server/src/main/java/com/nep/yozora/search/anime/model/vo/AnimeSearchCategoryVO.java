package com.nep.yozora.search.anime.model.vo;

import com.nep.yozora.search.anime.model.doc.AnimeEsCategory;

/**
 * 搜索结果番剧所属分类简要视图
 */
public record AnimeSearchCategoryVO(
        String id,
        String code,
        String name) {

    public static AnimeSearchCategoryVO of(AnimeEsCategory category) {
        if (category == null) {
            return null;
        }
        return new AnimeSearchCategoryVO(
                category.id() != null ? String.valueOf(category.id()) : null,
                category.code(),
                category.name());
    }
}
