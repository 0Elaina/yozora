package com.nep.yozora.interaction.comment.model.enums;

/**
 * 评论治理状态枚举
 */
public enum CommentStatus {
    NORMAL,
    BLOCKED,
    DELETED;

    public boolean isModerable() {
        return this == NORMAL || this == BLOCKED;
    }
}
