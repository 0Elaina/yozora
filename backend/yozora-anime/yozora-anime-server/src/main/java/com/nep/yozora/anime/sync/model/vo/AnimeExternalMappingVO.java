package com.nep.yozora.anime.sync.model.vo;

import java.time.OffsetDateTime;

import com.nep.yozora.anime.sync.model.entity.AnimeExternalMapping;
import com.nep.yozora.anime.sync.model.enums.ExternalSource;
import com.nep.yozora.anime.sync.model.enums.ExternalSyncStatus;

import lombok.Builder;

/**
 * 番剧外部数据源映射视图
 */
@Builder
public record AnimeExternalMappingVO(
        String id,
        String animeId,
        ExternalSource source,
        String externalId,
        String externalUrl,
        boolean autoSyncEnabled,
        ExternalSyncStatus lastSyncStatus,
        String lastSyncError,
        OffsetDateTime lastSyncedAt,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    public static AnimeExternalMappingVO of(AnimeExternalMapping mapping) {
        return AnimeExternalMappingVO.builder()
                .id(String.valueOf(mapping.getId()))
                .animeId(String.valueOf(mapping.getAnimeId()))
                .source(mapping.getSource())
                .externalId(mapping.getExternalId())
                .externalUrl(mapping.getExternalUrl())
                .autoSyncEnabled(Boolean.TRUE.equals(mapping.getAutoSyncEnabled()))
                .lastSyncStatus(mapping.getLastSyncStatus())
                .lastSyncError(mapping.getLastSyncError())
                .lastSyncedAt(mapping.getLastSyncedAt())
                .createdAt(mapping.getCreatedAt())
                .updatedAt(mapping.getUpdatedAt())
                .build();
    }
}
