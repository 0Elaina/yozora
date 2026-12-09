package com.nep.yozora.anime.category.model.vo;

import java.time.OffsetDateTime;

import com.nep.yozora.anime.category.model.entity.Category;
import com.nep.yozora.anime.category.model.enums.CategoryStatus;

import lombok.Builder;

/**
 * 管理端分类视图
 */
@Builder
public record CategoryVO(
        String id,
        String code,
        String name,
        Integer sortOrder,
        CategoryStatus status,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    public static CategoryVO of(Category category) {
        return builder()
                .id(String.valueOf(category.getId()))
                .code(category.getCode())
                .name(category.getName())
                .sortOrder(category.getSortOrder())
                .status(category.getStatus())
                .createdAt(category.getCreatedAt())
                .updatedAt(category.getUpdatedAt())
                .build();
    }
}
