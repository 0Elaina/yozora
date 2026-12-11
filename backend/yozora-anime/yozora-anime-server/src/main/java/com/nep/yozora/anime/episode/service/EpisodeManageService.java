package com.nep.yozora.anime.episode.service;

import com.nep.yozora.anime.episode.model.dto.BatchCreateEpisodesRequest;
import com.nep.yozora.anime.episode.model.dto.ReorderEpisodesRequest;
import com.nep.yozora.anime.episode.model.dto.SaveEpisodeRequest;
import com.nep.yozora.anime.episode.model.vo.BatchCreateEpisodesVO;

public interface EpisodeManageService {

    /**
     * 为指定番剧创建草稿剧集
     *
     * @param animeId 番剧ID
     * @param request 保存剧集请求参数
     * @return 新建剧集的ID字符串
     */
    String createEpisode(Long animeId, SaveEpisodeRequest request);

    /**
     * 为指定番剧批量创建草稿剧集
     *
     * @param animeId 番剧ID
     * @param request 批量创建剧集请求参数
     * @return 批量创建结果视图对象，包含成功数量与跳过项列表
     */
    BatchCreateEpisodesVO batchCreateEpisodes(Long animeId, BatchCreateEpisodesRequest request);

    /**
     * 更新指定剧集的基本信息
     *
     * @param episodeId 剧集ID
     * @param request   保存剧集请求参数
     */
    void updateEpisode(Long episodeId, SaveEpisodeRequest request);

    /**
     * 批量调整指定番剧下剧集的排序值
     *
     * @param animeId 番剧ID
     * @param request 剧集排序请求参数
     */
    void reorderEpisodes(Long animeId, ReorderEpisodesRequest request);

}
