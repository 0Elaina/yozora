package com.nep.yozora.anime.episode.service;

import java.util.List;

import com.nep.yozora.anime.episode.model.dto.EpisodeVideoManageQuery;
import com.nep.yozora.anime.episode.model.vo.EpisodePlayVO;
import com.nep.yozora.anime.episode.model.vo.EpisodeVideoManageItemVO;
import com.nep.yozora.anime.episode.model.vo.EpisodeVideoVO;
import com.nep.yozora.common.core.response.PageResult;

/**
 * 分集视频查询服务
 */
public interface EpisodeVideoQueryService {

    /**
     * 查询已上架分集的公开 HLS 播放源信息
     *
     * @param episodeId 分集 ID
     * @return 公开播放源视图
     */
    EpisodePlayVO getPublicEpisodePlayInfo(Long episodeId);

    /**
     * 查询管理端指定分集下未废弃的视频版本列表
     *
     * @param episodeId 分集 ID
     * @return 分集视频版本列表
     */
    List<EpisodeVideoVO> listManageVideos(Long episodeId);

    /**
     * 分页查询管理端全局分集视频转码列表（附带番剧与分集摘要信息）
     *
     * @param query 分页与筛选参数
     * @return 分集视频转码分页结果
     */
    PageResult<EpisodeVideoManageItemVO> pageManageVideos(EpisodeVideoManageQuery query);
}
