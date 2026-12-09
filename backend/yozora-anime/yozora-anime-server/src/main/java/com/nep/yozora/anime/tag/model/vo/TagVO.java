package com.nep.yozora.anime.tag.model.vo;

import java.time.OffsetDateTime;

import com.nep.yozora.anime.tag.model.entity.Tag;
import com.nep.yozora.anime.tag.model.enums.TagStatus;

import lombok.Builder;

/**
 * 管理端标签视图
 */
@Builder
public record TagVO(
        String id,
        String name,
        Boolean featured,
        Integer sortOrder,
        TagStatus status,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    public static TagVO of(Tag tag) {
        return builder()
                .id(String.valueOf(tag.getId()))
                .name(tag.getName())
                .featured(tag.getFeatured())
                .sortOrder(tag.getSortOrder())
                .status(tag.getStatus())
                .createdAt(tag.getCreatedAt())
                .updatedAt(tag.getUpdatedAt())
                .build();
    }
}
