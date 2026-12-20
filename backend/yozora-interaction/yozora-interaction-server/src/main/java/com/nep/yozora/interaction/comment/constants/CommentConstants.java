package com.nep.yozora.interaction.comment.constants;

/**
 * 评论与回复子域通用常量
 */
public final class CommentConstants {

    private CommentConstants() {
    }

    public static final int CONTENT_MAX_LENGTH = 1000;

    public static final int KEYWORD_MAX_LENGTH = 100;

    public static final int BATCH_MAX_SIZE = 100;

    public static final int PREVIEW_REPLY_LIMIT = 3;

    /** 允许常规换行与制表符，禁止其余 ASCII 控制字符 */
    public static final String CONTENT_NO_ILLEGAL_CTRL_PATTERN = "^[^\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F]*$";
}
