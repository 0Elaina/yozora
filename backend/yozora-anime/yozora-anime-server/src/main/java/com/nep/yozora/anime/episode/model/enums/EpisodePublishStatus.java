package com.nep.yozora.anime.episode.model.enums;

import java.util.List;

/**
 * 分集平台上下架状态枚举
 */
public enum EpisodePublishStatus {
    DRAFT,
    PUBLISHED,
    OFFLINE;

    private static final List<EpisodePublishStatus> MANAGEABLE_TARGETS = List.of(PUBLISHED, OFFLINE);

    /**
     * 判断当前状态是否允许作为上下架接口的目标状态
     *
     * @return 允许返回 true，否则返回 false
     */
    public boolean isManageableTarget() {
        return MANAGEABLE_TARGETS.contains(this);
    }
}
