package com.nep.yozora.anime.tag.model.vo;

import com.nep.yozora.anime.tag.model.entity.Tag;

import lombok.Builder;

/**
 * C 端公开标签选项视图
 */
@Builder
public record TagOptionVO(
        String id,
        String name,
        Boolean featured,
        Integer sortOrder) {

    public static TagOptionVO of(Tag tag) {
        return builder()
                .id(String.valueOf(tag.getId()))
                .name(tag.getName())
                .featured(tag.getFeatured())
                .sortOrder(tag.getSortOrder())
                .build();
    }
}
