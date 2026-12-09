package com.nep.yozora.anime.tag.model.entity;

import java.time.OffsetDateTime;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.nep.yozora.anime.tag.model.enums.TagStatus;

import lombok.Getter;
import lombok.Setter;

/**
 * 番剧标签实体，映射 tags 表
 */
@Getter
@Setter
@TableName("tags")
public class Tag {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String name;
    private Boolean featured;
    private Integer sortOrder;
    private TagStatus status;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}
