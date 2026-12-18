package com.nep.yozora.anime.episode.service;

import java.time.OffsetDateTime;
import java.util.Collection;

import com.nep.yozora.anime.episode.model.dto.BindEpisodeVideoRequest;
import com.nep.yozora.anime.episode.model.vo.BindEpisodeVideoVO;

/**
 * 分集视频管理服务接口
 */
public interface EpisodeVideoManageService {

    /**
     * 为分集绑定视频并创建 HLS 转码任务
     *
     * @param episodeId 分集 ID
     * @param request   绑定视频请求参数
     * @return 视频绑定结果，包含视频版本 ID 与转码任务 ID
     */
    BindEpisodeVideoVO bindVideo(Long episodeId, BindEpisodeVideoRequest request);

    /**
     * 重试失败状态的分集视频转码任务
     *
     * @param episodeId 分集 ID
     * @param videoId   视频版本 ID
     */
    void retryVideo(Long episodeId, Long videoId);

    /**
     * 将冷却期内未删除且已就绪的视频版本切换为分集当前生效视频
     *
     * @param episodeId 分集 ID
     * @param videoId   目标视频版本 ID
     */
    void activateVideo(Long episodeId, Long videoId);

    /**
     * 解绑分集当前生效视频并使其进入冷却期等待延迟回收
     *
     * @param episodeId 分集 ID
     */
    void unbindActiveVideo(Long episodeId);

    /**
     * 立即废弃指定非生效、非处理中的视频版本
     *
     * @param episodeId 分集 ID
     * @param videoId   目标视频版本 ID
     */
    void deleteVideo(Long episodeId, Long videoId);

    /**
     * 按分集 ID 集合批量将关联未删视频标记为淘汰进入冷却期
     *
     * @param episodeIds 分集 ID 集合
     * @param retiredAt  淘汰时间
     */
    void retireVideosByEpisodeIds(Collection<Long> episodeIds, OffsetDateTime retiredAt);
}
