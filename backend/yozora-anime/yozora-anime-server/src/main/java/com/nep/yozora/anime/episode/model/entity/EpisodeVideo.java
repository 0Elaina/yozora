package com.nep.yozora.anime.episode.model.entity;

import java.time.OffsetDateTime;
import java.util.List;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.nep.yozora.anime.episode.model.enums.EpisodeVideoStatus;
import com.nep.yozora.common.mybatis.handler.PgJsonbTypeHandler;
import com.nep.yozora.file.api.model.dto.VideoHlsVariantDTO;

import lombok.Getter;
import lombok.Setter;

/**
 * 分集视频版本实体，映射 episode_videos 表
 */
@Getter
@Setter
@TableName(value = "episode_videos", autoResultMap = true)
public class EpisodeVideo {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long episodeId;
    private Long sourceFileId;
    private Integer attemptCount;
    private String outputPrefix;
    private EpisodeVideoStatus status;
    private Integer durationSeconds;
    private Integer sourceWidth;
    private Integer sourceHeight;
    private String masterPlaylistKey;

    @TableField(typeHandler = PgJsonbTypeHandler.class)
    private List<VideoHlsVariantDTO> variants;

    private String errorMessage;
    private OffsetDateTime finishedAt;
    private OffsetDateTime replacedAt;
    private OffsetDateTime deletedAt;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}
