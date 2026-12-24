package com.nep.yozora.file.api.model.enums;

/**
 * 文件资产生命周期状态
 */
public enum FileStatus {
    /**
     * 已校验转正可用
     */
    AVAILABLE,
    /**
     * 已逻辑删除（等待定时任务延迟物理清理）
     */
    DELETED
}
