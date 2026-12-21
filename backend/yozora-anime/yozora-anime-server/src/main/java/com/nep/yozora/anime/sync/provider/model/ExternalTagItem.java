package com.nep.yozora.anime.sync.provider.model;

/**
 * 外部数据源番剧标签项（带热度票数）
 */
public record ExternalTagItem(
        String name,
        int count) {
}
