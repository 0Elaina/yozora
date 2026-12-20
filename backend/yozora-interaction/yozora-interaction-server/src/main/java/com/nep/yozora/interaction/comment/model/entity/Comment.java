package com.nep.yozora.interaction.comment.model.entity;

import java.time.OffsetDateTime;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.nep.yozora.interaction.comment.model.enums.CommentStatus;
import com.nep.yozora.interaction.comment.model.enums.CommentTargetType;

import lombok.Getter;
import lombok.Setter;

/**
 * 番剧讨论区与分集评论实体，映射 comments 表
 */
@Getter
@Setter
@TableName("comments")
public class Comment {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long animeId;

    private CommentTargetType targetType;

    private Long targetId;

    private Long rootId;

    private Long parentId;

    private Long replyToUserId;

    private Long userId;

    private String content;

    private Integer replyCount;

    private Integer likeCount;

    private CommentStatus status;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;

    public boolean isRoot() {
        return rootId == null;
    }
}
