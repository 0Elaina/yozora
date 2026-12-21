package com.nep.yozora.anime.sync.provider.model;

import java.util.List;

/**
 * 外部数据源分集窗口拉取结果（支持长篇连载跨次同步推进游标与尾部回看）
 */
public record ExternalEpisodePage(
        List<ExternalEpisodeDetail> episodes,
        int startOffset,
        int nextOffset,
        int rawTotal,
        boolean complete) {

    public static final int DEFAULT_TAIL_LOOKBACK = 50;

    public static ExternalEpisodePage empty() {
        return new ExternalEpisodePage(List.of(), 0, 0, 0, false);
    }

    /**
     * 是否从第 0 条起完整拉取了外部源全部分集（仅完整快照可用于完结状态推导）
     */
    public boolean isFullSeriesSnapshot() {
        return startOffset == 0 && complete;
    }

    /**
     * 计算下一次增量同步应当使用的外部源偏移游标
     * 未拉到末尾时继续向后推进；到达末尾后保留尾部回看窗口，既能捕捉新增分集也能更新近期标题与播出日期
     */
    public int nextCursorOffset() {
        if (!complete) {
            return Math.max(0, nextOffset);
        }
        int effectiveTotal = Math.max(rawTotal, nextOffset);
        return Math.max(0, effectiveTotal - DEFAULT_TAIL_LOOKBACK);
    }
}
