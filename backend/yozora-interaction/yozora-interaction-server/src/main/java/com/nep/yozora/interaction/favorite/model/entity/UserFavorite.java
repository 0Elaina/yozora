package com.nep.yozora.interaction.favorite.model.entity;

import java.time.OffsetDateTime;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/**
 * 用户番剧收藏实体，映射 user_favorites 表
 */
@Getter
@Setter
@TableName("user_favorites")
public class UserFavorite {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long userId;
    private Long animeId;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;
}
