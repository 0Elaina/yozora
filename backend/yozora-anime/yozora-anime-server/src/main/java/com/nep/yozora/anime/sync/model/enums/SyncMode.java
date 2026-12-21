package com.nep.yozora.anime.sync.model.enums;

/**
 * 增量同步字段合并策略
 */
public enum SyncMode {
    /** 仅补缺空字段并刷新动态进展（连载状态/总集数/放送星期）及新增分集，不覆盖人工修改 */
    FILL_MISSING,
    /** 覆写外部元数据文本字段并刷新进展与分集（不改上下架状态、不删已有分集与视频） */
    OVERWRITE_METADATA
}
