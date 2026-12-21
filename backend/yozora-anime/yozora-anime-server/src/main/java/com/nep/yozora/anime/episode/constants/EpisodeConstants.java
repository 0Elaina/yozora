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

    /** 分集编号最大长度 */
    public static final int MAX_EPISODE_NUMBER_LENGTH = 16;

    /** 分集标题最大长度 */
    public static final int MAX_TITLE_LENGTH = 120;

    /** 分集原名最大长度 */
    public static final int MAX_ORIGINAL_TITLE_LENGTH = 120;

    /** 分集简介最大长度 */
    public static final int MAX_SUMMARY_LENGTH = 1000;

    /** 外部导入各分集类型排序权重区间（全部严格位于 [0, 99999] 内） */
    public static final int MAIN_SORT_MAX = 69990;
    public static final int SP_SORT_BASE = 70000;
    public static final int SP_SORT_MAX = 84990;
    public static final int PV_SORT_BASE = 85000;
    public static final int PV_SORT_MAX = 99990;
}
