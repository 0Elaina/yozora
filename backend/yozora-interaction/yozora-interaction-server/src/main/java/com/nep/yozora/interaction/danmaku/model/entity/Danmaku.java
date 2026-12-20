package com.nep.yozora.interaction.danmaku.model.entity;

import java.time.OffsetDateTime;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.nep.yozora.interaction.danmaku.model.enums.DanmakuMode;
import com.nep.yozora.interaction.danmaku.model.enums.DanmakuStatus;

import lombok.Getter;
import lombok.Setter;

/**
 * 分集点播时间轴弹幕实体，映射 danmakus 表
 */
@Getter
@Setter
@TableName("danmakus")
public class Danmaku {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long animeId;

    private Long episodeId;

    private Long userId;

    private Integer timeMs;

    private DanmakuMode mode;

    private String color;

    private String content;

    private DanmakuStatus status;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}
