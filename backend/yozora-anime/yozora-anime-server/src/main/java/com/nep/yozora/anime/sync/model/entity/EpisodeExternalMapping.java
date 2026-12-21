package com.nep.yozora.anime.sync.model.entity;

import java.time.OffsetDateTime;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.nep.yozora.anime.sync.model.enums.ExternalSource;

import lombok.Getter;
import lombok.Setter;

/**
 * 分集外部数据源映射实体，映射 episode_external_mappings 表
 */
@Getter
@Setter
@TableName("episode_external_mappings")
public class EpisodeExternalMapping {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long animeId;
    private Long episodeId;
    private ExternalSource source;
    private String externalEpisodeId;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}
