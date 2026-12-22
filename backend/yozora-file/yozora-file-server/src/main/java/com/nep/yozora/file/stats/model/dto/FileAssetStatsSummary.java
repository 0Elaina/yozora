package com.nep.yozora.file.stats.model.dto;

/**
 * 可用文件资产聚合统计结果
 */
public record FileAssetStatsSummary(
        long availableFiles,
        long boundFiles,
        long imageFiles,
        long videoFiles,
        long totalAvailableBytes,
        long totalBoundBytes) {

    public static FileAssetStatsSummary empty() {
        return new FileAssetStatsSummary(0L, 0L, 0L, 0L, 0L, 0L);
    }
}
