package com.nep.yozora.search.common.model.vo;

import com.nep.yozora.search.common.model.doc.AnimeEsCategory;

/**
 * 番剧卡片所属分类简要视图（跨搜索与排行榜复用）
 */
public record AnimeCardCategoryVO(
        String id,
        String code,
        String name) {

    public static AnimeCardCategoryVO of(AnimeEsCategory category) {
        if (category == null) {
            return null;
        }
        return new AnimeCardCategoryVO(
                category.id() != null ? String.valueOf(category.id()) : null,
                category.code(),
                category.name());
    }
}
