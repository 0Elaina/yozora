package com.nep.yozora.file.api.constants;

import java.util.Locale;

import com.nep.yozora.file.api.model.enums.FileJobStatus;
import com.nep.yozora.file.api.model.enums.FileJobType;

/**
 * 文件服务对外领域事件 MQ 常量
 */
public final class FileEventConstants {

    private FileEventConstants() {
    }

    public static final String EXCHANGE = "yozora.file.events";

    public static final String EVENT_TYPE_JOB_FINISHED = "FILE_JOB_FINISHED";

    public static final String ROUTING_KEY_PREFIX_JOB = "file.job.";

    public static final String ROUTING_KEY_VIDEO_HLS_ALL = "file.job.video-hls.#";

    public static final String ROUTING_KEY_VIDEO_HLS_SUCCEEDED = "file.job.video-hls.succeeded";

    public static final String ROUTING_KEY_VIDEO_HLS_FAILED = "file.job.video-hls.failed";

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
