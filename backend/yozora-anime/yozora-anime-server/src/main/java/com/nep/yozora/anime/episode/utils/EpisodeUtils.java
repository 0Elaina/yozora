package com.nep.yozora.anime.episode.utils;

import com.nep.yozora.anime.episode.constants.EpisodeConstants;

public final class EpisodeUtils {
    private EpisodeUtils() {
    }

    public static int nextSortOrder(Integer currentMax) {
        int base = currentMax == null ? 0 : currentMax;
        return Math.min(base + EpisodeConstants.DEFAULT_SORT_STEP, EpisodeConstants.MAX_SORT_ORDER);
    }

}
