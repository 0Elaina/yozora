package com.nep.yozora.anime.stats.model.dto;

/**
 * 分集视频转码状态聚合结果
 */
public record AnimeVideoStatsSummary(
        long processingVideos,
        long failedVideos) {

    public static AnimeVideoStatsSummary empty() {
        return new AnimeVideoStatsSummary(0L, 0L);
    }
}
