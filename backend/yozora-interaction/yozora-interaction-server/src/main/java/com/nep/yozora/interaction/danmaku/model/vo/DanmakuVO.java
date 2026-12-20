package com.nep.yozora.interaction.danmaku.model.vo;

import java.time.OffsetDateTime;

import com.nep.yozora.interaction.danmaku.model.entity.Danmaku;
import com.nep.yozora.interaction.danmaku.model.enums.DanmakuMode;

import lombok.Builder;

/**
 * C 端分集弹幕时间轴展示视图
 */
@Builder
public record DanmakuVO(
        String id,
        int timeMs,
        DanmakuMode mode,
        String color,
        String content,
        boolean mine,
        OffsetDateTime createdAt) {

    public static DanmakuVO of(Danmaku danmaku, Long currentUserId) {
        return DanmakuVO.builder()
                .id(String.valueOf(danmaku.getId()))
                .timeMs(danmaku.getTimeMs())
                .mode(danmaku.getMode())
                .color(danmaku.getColor())
                .content(danmaku.getContent())
                .mine(currentUserId != null && currentUserId.equals(danmaku.getUserId()))
                .createdAt(danmaku.getCreatedAt())
                .build();
    }
}
