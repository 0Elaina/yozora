package com.nep.yozora.anime.sync.model.entity;

import java.time.OffsetDateTime;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.nep.yozora.anime.sync.model.enums.ExternalSource;
import com.nep.yozora.anime.sync.model.enums.ExternalSyncStatus;

import lombok.Getter;
import lombok.Setter;

/**
 * 番剧外部数据源映射实体，映射 anime_external_mappings 表
 */
@Getter
@Setter
@TableName("anime_external_mappings")
public class AnimeExternalMapping {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long animeId;
    private ExternalSource source;
    private String externalId;
    private String externalUrl;
    private Boolean autoSyncEnabled;
    private Integer episodeSyncOffset;
    private ExternalSyncStatus lastSyncStatus;
    private String lastSyncError;
    private OffsetDateTime lastSyncedAt;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}
