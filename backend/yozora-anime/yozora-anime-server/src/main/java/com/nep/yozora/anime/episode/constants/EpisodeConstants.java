package com.nep.yozora.anime.episode.constants;

/**
 * 分集子域业务常量
 */
public final class EpisodeConstants {

    private EpisodeConstants() {
    }

    /** 新增或批量新增分集未传排序权重时的默认递增步长 */
    public static final int DEFAULT_SORT_STEP = 10;

    /** 分集排序权重下限 */
    public static final int MIN_SORT_ORDER = 0;

    /** 分集排序权重上限 */
    public static final int MAX_SORT_ORDER = 99999;
}
