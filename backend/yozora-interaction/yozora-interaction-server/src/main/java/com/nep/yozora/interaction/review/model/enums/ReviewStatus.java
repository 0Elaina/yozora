package com.nep.yozora.interaction.review.model.enums;

/**
 * 番剧评价治理状态枚举
 */
public enum ReviewStatus {
    NORMAL,
    BLOCKED,
    DELETED;

    public boolean isModerable() {
        return this == NORMAL || this == BLOCKED;
    }
}
