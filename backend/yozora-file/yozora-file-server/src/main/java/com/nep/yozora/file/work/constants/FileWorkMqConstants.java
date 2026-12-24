package com.nep.yozora.file.work.constants;

/**
 * 文件服务异步工作队列 MQ 常量
 */
public final class FileWorkMqConstants {

    private FileWorkMqConstants() {
    }

    public static final String SERVICE_NAME = "yozora-file";

    public static final String VIDEO_TRANSCODE_QUEUE = "yozora-file.work.video-hls.queue";

    public static final String MEDIA_CLEANUP_QUEUE = "yozora-file.work.media-cleanup.queue";

    public static final String VIDEO_TRANSCODE_LISTENER_FACTORY = "videoTranscodeListenerContainerFactory";

    public static final int MAX_ERROR_MESSAGE_LENGTH = 1000;
}
