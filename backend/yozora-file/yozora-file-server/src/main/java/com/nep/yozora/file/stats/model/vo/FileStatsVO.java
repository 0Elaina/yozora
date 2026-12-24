package com.nep.yozora.file.stats.model.vo;

/**
 * 管理端文件资产与存储占用概览统计视图
 */
public record FileStatsVO(
        long availableFiles,
        long boundFiles,
        long imageFiles,
        long videoFiles,
        long totalAvailableBytes,
        long totalBoundBytes) {
}
