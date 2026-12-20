package com.nep.yozora.interaction.stats.model.entity;

import java.time.OffsetDateTime;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/**
 * 番剧互动统计实体，映射 anime_stats 表
 */
@Getter
@Setter
@TableName("anime_stats")
public class AnimeStats {

    @TableId(type = IdType.INPUT)
    private Long animeId;

    private Integer favoriteCount;

    private Integer danmakuCount;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;

    public static int getFavoriteCount(AnimeStats stats) {
        return stats != null && stats.getFavoriteCount() != null
                ? stats.getFavoriteCount()
                : 0;
    }

    public static int getDanmakuCount(AnimeStats stats) {
        return stats != null && stats.getDanmakuCount() != null
                ? stats.getDanmakuCount()
                : 0;
    }
}
