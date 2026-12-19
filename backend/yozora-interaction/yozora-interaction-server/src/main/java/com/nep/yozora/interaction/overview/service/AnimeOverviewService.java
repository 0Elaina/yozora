package com.nep.yozora.interaction.overview.service;

import com.nep.yozora.interaction.overview.model.vo.AnimeInteractionOverviewVO;

public interface AnimeOverviewService {

    /**
     * 获取指定番剧的互动概览信息
     *
     * @param animeId 番剧 ID
     * @param userId  当前用户 ID，未登录时为 null
     * @return 番剧互动概览 VO
     */
    AnimeInteractionOverviewVO getAnimeOverview(Long animeId, Long userId);
}
