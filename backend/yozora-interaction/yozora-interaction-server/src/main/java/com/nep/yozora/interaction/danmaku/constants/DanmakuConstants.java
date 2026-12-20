package com.nep.yozora.interaction.danmaku.constants;

/**
 * 弹幕子域通用常量
 */
public final class DanmakuConstants {

    private DanmakuConstants() {
    }

    public static final String DEFAULT_COLOR = "#FFFFFF";

    public static final String COLOR_PATTERN = "^#[0-9A-Fa-f]{6}$";

    public static final String NO_CONTROL_CHAR_PATTERN = "^[^\\p{Cntrl}]*$";

    public static final int CONTENT_MAX_LENGTH = 100;

    public static final int BATCH_MAX_SIZE = 100;
}
