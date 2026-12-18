package com.nep.yozora.anime.episode.constants;

/**
 * 分集视频 MQ 协议与清理调度常量
 */
public final class EpisodeVideoConstants {

    private EpisodeVideoConstants() {
    }

    public static final String FILE_JOB_FINISHED_QUEUE = "yozora.anime.file-job-finished.queue";

    public static final int MAX_SYNC_CONSECUTIVE_FAILURES = 3;
}
