package com.nep.yozora.file.stats.model.vo;

/**
 * 管理端文件资产与异步转码任务概览统计视图
 */
public record FileStatsVO(
        long availableFiles,
        long boundFiles,
        long imageFiles,
        long videoFiles,
        long totalAvailableBytes,
        long totalBoundBytes,
        long pendingJobs,
        long processingJobs,
        long succeededJobs,
        long failedJobs) {
}
