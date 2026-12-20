package com.nep.yozora.interaction.review.model.entity;

import java.time.OffsetDateTime;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.nep.yozora.interaction.review.model.enums.ReviewStatus;

import lombok.Getter;
import lombok.Setter;

/**
 * 番剧评分与短评实体，映射 anime_reviews 表
 */
@Getter
@Setter
@TableName("anime_reviews")
public class AnimeReview {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long animeId;

    private Long userId;

    private Integer score;

    private String content;

    private Integer likeCount;

    private ReviewStatus status;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}
