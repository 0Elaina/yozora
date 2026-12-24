package com.nep.yozora.file.api.constants;

import java.util.Locale;

import com.nep.yozora.file.api.model.enums.FileJobStatus;
import com.nep.yozora.file.api.model.enums.FileJobType;
import com.nep.yozora.file.api.model.enums.VideoTranscodeStatus;

/**
 * 文件服务对外领域事件与异步工作命令 MQ 常量
 */
public final class FileEventConstants {

    private FileEventConstants() {
    }

    public static final String EXCHANGE = "yozora.file.events";

    public static final String WORK_EXCHANGE = "yozora.file.work";

    public static final String EVENT_TYPE_VIDEO_TRANSCODE_REQUESTED = "VIDEO_TRANSCODE_REQUESTED";

    public static final String EVENT_TYPE_VIDEO_TRANSCODE_FINISHED = "VIDEO_TRANSCODE_FINISHED";

    public static final String EVENT_TYPE_MEDIA_CLEANUP_REQUESTED = "MEDIA_CLEANUP_REQUESTED";

    public static final String ROUTING_KEY_VIDEO_HLS_REQUEST = "file.work.video-hls";

    public static final String ROUTING_KEY_MEDIA_CLEANUP_REQUEST = "file.work.media-cleanup";

    public static final String ROUTING_KEY_VIDEO_TRANSCODE_ALL = "file.video.transcode.#";

    public static final String ROUTING_KEY_VIDEO_TRANSCODE_SUCCEEDED = "file.video.transcode.succeeded";

    public static final String ROUTING_KEY_VIDEO_TRANSCODE_FAILED = "file.video.transcode.failed";

    public static final String EVENT_TYPE_JOB_FINISHED = "FILE_JOB_FINISHED";

    public static final String ROUTING_KEY_PREFIX_JOB = "file.job.";

    public static final String ROUTING_KEY_VIDEO_HLS_ALL = "file.job.video-hls.#";

    public static final String ROUTING_KEY_VIDEO_HLS_SUCCEEDED = "file.job.video-hls.succeeded";

    public static final String ROUTING_KEY_VIDEO_HLS_FAILED = "file.job.video-hls.failed";

    /**
     * 按视频转码终态推导完成事件路由键
     *
     * @param status 视频转码终态
     * @return 领域事件路由键
     */
    public static String videoTranscodeFinishedRoutingKey(VideoTranscodeStatus status) {
        if (status == null) {
            throw new IllegalArgumentException("视频转码终态不能为空");
        }
        return switch (status) {
            case SUCCEEDED -> ROUTING_KEY_VIDEO_TRANSCODE_SUCCEEDED;
            case FAILED -> ROUTING_KEY_VIDEO_TRANSCODE_FAILED;
        };
    }

    /**
     * 按任务类型与终态推导完成事件路由键
     *
     * @param jobType 任务类型
     * @param status  任务终态
     * @return 领域事件路由键
     */
    public static String jobFinishedRoutingKey(FileJobType jobType, FileJobStatus status) {
        if (jobType == null || status == null || !status.isTerminal()) {
            throw new IllegalArgumentException("仅终态任务支持生成完成事件路由键");
        }
        return ROUTING_KEY_PREFIX_JOB + jobType.getRoutingSegment() + "." + status.name().toLowerCase(Locale.ROOT);
    }
}
