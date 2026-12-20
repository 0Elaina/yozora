package com.nep.yozora.interaction.review.constants;

/**
 * 番剧评分与短评子域通用常量
 */
public final class ReviewConstants {

    private ReviewConstants() {
    }

    public static final int SCORE_MIN = 1;

    public static final int SCORE_MAX = 10;

    public static final int CONTENT_MAX_LENGTH = 500;

    public static final int KEYWORD_MAX_LENGTH = 100;

    public static final int BATCH_MAX_SIZE = 100;

    /** 允许常规换行与制表符，禁止其余 ASCII 控制字符 */
    public static final String CONTENT_NO_ILLEGAL_CTRL_PATTERN = "^[^\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F]*$";
}
