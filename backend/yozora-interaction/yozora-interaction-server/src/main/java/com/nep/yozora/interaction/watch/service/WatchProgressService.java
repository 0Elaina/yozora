package com.nep.yozora.interaction.watch.service;

import java.util.List;

import com.nep.yozora.interaction.watch.model.dto.ReportWatchProgressRequest;
import com.nep.yozora.interaction.watch.model.vo.EpisodeProgressVO;

public interface WatchProgressService {

    /**
     * 上报分集播放进度并同步刷新番剧最近观看历史
     *
     * @param userId    用户 ID
     * @param episodeId 分集 ID
     * @param request   上报进度请求
     * @return 更新后的分集播放进度视图
     */
    EpisodeProgressVO reportProgress(Long userId, Long episodeId, ReportWatchProgressRequest request);

    /**
     * 查询当前用户指定分集的播放进度
     *
     * @param userId    用户 ID
     * @param episodeId 分集 ID
     * @return 分集播放进度视图，未观看过时返回 null
     */
    EpisodeProgressVO getEpisodeProgress(Long userId, Long episodeId);

    /**
     * 查询当前用户在指定番剧下的全部分集播放进度
     *
     * @param userId  用户 ID
     * @param animeId 番剧 ID
     * @return 分集播放进度视图列表
     */
    List<EpisodeProgressVO> listAnimeProgresses(Long userId, Long animeId);
}
