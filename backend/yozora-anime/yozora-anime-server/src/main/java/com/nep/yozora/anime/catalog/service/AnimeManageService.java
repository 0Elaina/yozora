package com.nep.yozora.anime.catalog.service;

import com.nep.yozora.anime.catalog.model.dto.SaveAnimeRequest;

public interface AnimeManageService {

    /**
     * 新增番剧
     *
     * @param request 番剧保存请求
     * @return 新增番剧ID
     */
    String createAnime(SaveAnimeRequest request);

    /**
     * 更新番剧信息及关联标签
     *
     * @param animeId 番剧 ID
     * @param request 番剧保存请求参数
     */
    void updateAnime(Long animeId, SaveAnimeRequest request);
}
