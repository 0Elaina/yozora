package com.nep.yozora.anime.catalog.service;

import com.nep.yozora.anime.catalog.model.dto.BatchUpdateAnimePublishStatusRequest;
import com.nep.yozora.anime.catalog.model.dto.UpdateAnimePublishStatusRequest;

public interface AnimePublishService {

    /**
     * 更新单个番剧上下架状态
     *
     * @param animeId 番剧 ID
     * @param request 上下架状态更新请求参数
     */
    void updatePublishStatus(Long animeId, UpdateAnimePublishStatusRequest request);

    /**
     * 批量更新番剧上下架状态
     *
     * @param request 批量上下架状态更新请求参数
     */
    void batchUpdatePublishStatus(BatchUpdateAnimePublishStatusRequest request);
}
