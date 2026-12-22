package com.nep.yozora.file.stats.model.dto;

/**
 * 文件异步处理任务状态聚合统计结果
 */
public record FileJobStatsSummary(
        long pendingJobs,
        long processingJobs,
        long succeededJobs,
        long failedJobs) {

    public static FileJobStatsSummary empty() {
        return new FileJobStatsSummary(0L, 0L, 0L, 0L);
    }
}
