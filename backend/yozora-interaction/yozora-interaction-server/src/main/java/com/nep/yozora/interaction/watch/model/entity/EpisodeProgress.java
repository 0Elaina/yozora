package com.nep.yozora.interaction.watch.model.entity;

import java.time.OffsetDateTime;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/**
 * 用户分集播放进度实体，映射 episode_progresses 表
 */
@Getter
@Setter
@TableName("episode_progresses")
public class EpisodeProgress {

    private Long userId;
    private Long episodeId;
    private Long animeId;
    private Integer progressSeconds;
    private Integer durationSeconds;
    private Boolean completed;
    private OffsetDateTime watchedAt;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}
