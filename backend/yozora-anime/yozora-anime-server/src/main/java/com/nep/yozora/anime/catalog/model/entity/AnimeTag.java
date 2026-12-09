package com.nep.yozora.anime.catalog.model.entity;

import java.time.OffsetDateTime;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/**
 * 番剧与标签多对多关联实体，映射 anime_tags 表
 */
@Getter
@Setter
@TableName("anime_tags")
public class AnimeTag {

    private Long animeId;
    private Long tagId;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;
}
