package com.nep.yozora.anime.episode.model.entity;

import java.time.LocalDate;
import java.time.OffsetDateTime;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.nep.yozora.anime.episode.model.enums.EpisodePublishStatus;
import com.nep.yozora.anime.episode.model.enums.EpisodeType;

import lombok.Getter;
import lombok.Setter;

/**
 * 番剧分集实体，映射 episodes 表
 */
@Getter
@Setter
@TableName("episodes")
public class Episode {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long animeId;
    private EpisodeType episodeType;
    private String episodeNumber;
    private String title;
    private String originalTitle;
    private String summary;
    private LocalDate airDate;
    private Integer durationSeconds;
    private Integer sortOrder;
    private EpisodePublishStatus publishStatus;
    private OffsetDateTime deletedAt;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}
