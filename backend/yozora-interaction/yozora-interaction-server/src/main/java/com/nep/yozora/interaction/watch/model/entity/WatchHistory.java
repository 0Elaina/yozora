package com.nep.yozora.interaction.watch.model.entity;

import java.time.OffsetDateTime;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/**
 * 用户番剧观看历史实体，映射 watch_histories 表
 */
@Getter
@Setter
@TableName("watch_histories")
public class WatchHistory {

    private Long userId;
    private Long animeId;
    private Long episodeId;
    private Integer progressSeconds;
    private Integer durationSeconds;
    private Boolean completed;
    private OffsetDateTime watchedAt;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}
