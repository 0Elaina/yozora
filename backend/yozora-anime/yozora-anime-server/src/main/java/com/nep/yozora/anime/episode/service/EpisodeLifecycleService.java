package com.nep.yozora.anime.episode.service;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;

import com.nep.yozora.anime.episode.model.dto.BatchDeleteEpisodesRequest;
import com.nep.yozora.anime.episode.model.dto.BatchUpdateEpisodePublishStatusRequest;
import com.nep.yozora.anime.episode.model.dto.UpdateEpisodePublishStatusRequest;

public interface EpisodeLifecycleService {

    /**
     * 更新单个剧集的发布状态
     *
     * @param episodeId 剧集ID
     * @param request   更新剧集发布状态请求参数
     */
    void updatePublishStatus(Long episodeId, UpdateEpisodePublishStatusRequest request);

    /**
     * 批量更新剧集的发布状态
     *
     * @param request 批量更新剧集发布状态请求参数
     */
    void batchUpdatePublishStatuses(BatchUpdateEpisodePublishStatusRequest request);

    /**
     * 逻辑删除单个剧集
     *
     * @param episodeId 剧集ID
     */
    void deleteEpisode(Long episodeId);

    /**
     * 批量逻辑删除剧集
     *
     * @param request 批量删除剧集请求参数
     */
    void batchDeleteEpisodes(BatchDeleteEpisodesRequest request);

    /**
     * 按番剧ID集合级联逻辑删除关联剧集
     *
     * @param animeIds  番剧ID集合
     * @param deletedAt 删除时间
     * @return 被级联删除的剧集ID列表
     */
    List<Long> cascadeDeleteByAnimeIds(Collection<Long> animeIds, OffsetDateTime deletedAt);

    /**
     * 清理指定番剧及剧集的关联缓存
     *
     * @param animeIds   番剧ID集合
     * @param episodeIds 剧集ID集合
     */
    void evictCachesForAnimes(Collection<Long> animeIds, Collection<Long> episodeIds);

    /**
     * 清理下架番剧关联的公开剧集缓存
     *
     * @param animeIds 下架番剧ID集合
     */
    void evictPublicCachesForOfflineAnimes(Collection<Long> animeIds);
}
