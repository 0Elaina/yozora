package com.nep.yozora.anime.catalog.model.vo;

import com.nep.yozora.anime.category.model.entity.Category;

/**
 * 番剧视图内嵌分类摘要
 */
public record AnimeCategoryBriefVO(
        String id,
        String code,
        String name) {

    public static AnimeCategoryBriefVO of(Category category) {
        if (category == null) {
            return null;
        }
        return new AnimeCategoryBriefVO(String.valueOf(category.getId()), category.getCode(), category.getName());
    }
}
