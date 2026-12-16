package com.nep.yozora.file.video.constants;

/**
 * 视频 HLS 转码与产物发布常量
 */
public final class HlsConstants {

    private HlsConstants() {
    }

    public static final String MASTER_PLAYLIST_NAME = "master.m3u8";

    public static final String SEGMENT_FILE_SUFFIX = ".ts";

    public static final String PLAYLIST_CONTENT_TYPE = "application/vnd.apple.mpegurl";

    public static final String SEGMENT_CONTENT_TYPE = "video/mp2t";

    public static final String SEGMENT_CACHE_CONTROL = "public, max-age=31536000, immutable";

    public static final String PLAYLIST_CACHE_CONTROL = "public, max-age=300";

    public static final int KEYFRAME_INTERVAL = 48;

    public static final int MAX_PROCESS_LOG_LINES = 40;

    public static final int MAX_ERROR_MESSAGE_LENGTH = 1000;
}
