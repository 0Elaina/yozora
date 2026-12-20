package com.nep.yozora.interaction.like.model.entity;

import java.time.OffsetDateTime;

import com.baomidou.mybatisplus.annotation.TableName;
import com.nep.yozora.interaction.like.model.enums.LikeTargetType;

import lombok.Getter;
import lombok.Setter;

/**
 * 用户互动内容通用点赞实体，映射 content_likes 表（复合主键由自定义 SQL 维护）
 */
@Getter
@Setter
@TableName("content_likes")
public class ContentLike {

    private Long userId;

    private LikeTargetType targetType;

    private Long targetId;

    private OffsetDateTime createdAt;
}
