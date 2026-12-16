package com.nep.yozora.file.job.constants;

/**
 * 文件处理任务内部 MQ 拓扑与消费容器常量
 */
public final class FileJobMqConstants {

    private FileJobMqConstants() {
    }

    public static final String SERVICE_NAME = "yozora-file";

    public static final String WORK_EXCHANGE = "yozora.file.job.direct";

    public static final String VIDEO_HLS_QUEUE = "yozora.file.job.video-hls.queue";

    public static final String VIDEO_HLS_ROUTING_KEY = "job.video-hls";

    public static final String DISPATCH_EVENT_TYPE = "FILE_JOB_DISPATCH";

    public static final String VIDEO_HLS_LISTENER_FACTORY = "videoHlsJobListenerContainerFactory";
}
