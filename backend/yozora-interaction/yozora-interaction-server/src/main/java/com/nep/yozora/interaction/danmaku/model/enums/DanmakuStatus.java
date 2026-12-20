package com.nep.yozora.interaction.danmaku.model.enums;

/**
 * 弹幕治理状态枚举
 */
public enum DanmakuStatus {
    NORMAL,
    HIDDEN,
    DELETED;

    public boolean isModerable() {
        return this == NORMAL || this == HIDDEN;
    }
}
