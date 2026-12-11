package com.nep.yozora.anime.episode.service;

import java.util.List;

import com.nep.yozora.anime.episode.model.dto.EpisodeManageQuery;
import com.nep.yozora.anime.episode.model.enums.EpisodeType;
import com.nep.yozora.anime.episode.model.vo.EpisodeDetailVO;
import com.nep.yozora.anime.episode.model.vo.EpisodeListVO;
import com.nep.yozora.anime.episode.model.vo.EpisodeManageDetailVO;
import com.nep.yozora.anime.episode.model.vo.EpisodeManageListVO;

public interface EpisodeQueryService {

    /**
     * 查询指定番剧下的公开剧集列表
     *
     * @param animeId     番剧ID
     * @param episodeType 剧集类型，为 null 时返回全部类型
     * @return 剧集列表视图对象
     */
    List<EpisodeListVO> listPublicEpisodes(Long animeId, EpisodeType episodeType);

    /**
     * 查询公开剧集详情
     *
     * @param episodeId 剧集ID
     * @return 剧集详情视图对象
     */
    EpisodeDetailVO getPublicEpisodeDetail(Long episodeId);

    /**
     * 查询管理端指定番剧下的剧集列表
     *
     * @param animeId 番剧ID
     * @param query   查询条件，为 null 时不附加筛选
     * @return 管理端剧集列表视图对象
     */
    List<EpisodeManageListVO> listManageEpisodes(Long animeId, EpisodeManageQuery query);

    /**
     * 查询管理端剧集详情
     *
     * @param episodeId 剧集ID
     * @return 管理端剧集详情视图对象
     */
    EpisodeManageDetailVO getManageEpisodeDetail(Long episodeId);

}
