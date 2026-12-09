package com.nep.yozora.anime.category.model.vo;

import com.nep.yozora.anime.category.model.entity.Category;

import lombok.Builder;

/**
 * C 端公开分类选项视图
 */
@Builder
public record CategoryOptionVO(
        String id,
        String code,
        String name,
        Integer sortOrder) {

    public static CategoryOptionVO of(Category category) {
        return builder()
                .id(String.valueOf(category.getId()))
                .code(category.getCode())
                .name(category.getName())
                .sortOrder(category.getSortOrder())
                .build();
    }
}
