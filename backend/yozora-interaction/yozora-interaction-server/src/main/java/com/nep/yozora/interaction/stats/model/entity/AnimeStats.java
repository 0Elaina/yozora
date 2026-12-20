package com.nep.yozora.interaction.stats.model.entity;

import java.math.BigDecimal;
import java.math.RoundingMode;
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

    private Integer ratingCount;

    private Long ratingSum;

    private Integer commentCount;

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

    public static int getRatingCount(AnimeStats stats) {
        return stats != null && stats.getRatingCount() != null
                ? stats.getRatingCount()
                : 0;
    }

    public static BigDecimal getAverageScore(AnimeStats stats) {
        int count = getRatingCount(stats);
        if (count <= 0 || stats.getRatingSum() == null) {
            return null;
        }
        return BigDecimal.valueOf(stats.getRatingSum())
                .divide(BigDecimal.valueOf(count), 1, RoundingMode.HALF_UP);
    }

    public static int getCommentCount(AnimeStats stats) {
        return stats != null && stats.getCommentCount() != null
                ? stats.getCommentCount()
                : 0;
    }
}
