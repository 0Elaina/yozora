package com.nep.yozora.interaction.watch.service.impl;

import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.nep.yozora.anime.api.client.EpisodeInternalClient;
import com.nep.yozora.anime.api.model.dto.EpisodeInternalSummaryDTO;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.interaction.api.constants.InteractionApiCode;
import com.nep.yozora.interaction.watch.config.InteractionWatchProperties;
import com.nep.yozora.interaction.watch.mapper.EpisodeProgressMapper;
import com.nep.yozora.interaction.watch.mapper.WatchHistoryMapper;
import com.nep.yozora.interaction.watch.model.dto.ReportWatchProgressRequest;
import com.nep.yozora.interaction.watch.model.entity.EpisodeProgress;
import com.nep.yozora.interaction.watch.model.vo.EpisodeProgressVO;
import com.nep.yozora.interaction.watch.service.WatchProgressService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class WatchProgressServiceImpl implements WatchProgressService {
    private final EpisodeProgressMapper episodeProgressMapper;
    private final WatchHistoryMapper watchHistoryMapper;
    private final EpisodeInternalClient episodeInternalClient;
    private final InteractionWatchProperties interactionWatchProperties;
    private final TransactionTemplate transactionTemplate;

    /**
     * 上报分集播放进度并同步刷新番剧最近观看历史
     *
     * @param userId    用户 ID
     * @param episodeId 分集 ID
     * @param request   上报进度请求
     * @return 更新后的分集播放进度视图
     */
    @Override
    public EpisodeProgressVO reportProgress(Long userId, Long episodeId, ReportWatchProgressRequest request) {
        // 入口优先记录接收时间，避免 Feign 耗时差异导致旧请求反超覆盖较新观看记录
        OffsetDateTime watchedAt = TimeUtils.utcNow();

        // 校验目标分集是否存在、可播放且具备有效时长
        ApiResponse<EpisodeInternalSummaryDTO> response = episodeInternalClient.getEpisode(episodeId);
        EpisodeInternalSummaryDTO episode = response != null ? response.data() : null;

        if (episode == null ||
                !episode.playable() ||
                episode.durationSeconds() == null ||
                episode.durationSeconds() <= 0) {
            throw new BusinessException(InteractionApiCode.WATCH_EPISODE_UNAVAILABLE);
        }

        // 限制上报进度不超过总时长，并判断是否达到完播阈值
        Long animeId = episode.animeId();
        int durationSeconds = episode.durationSeconds();
        int progressSeconds = Math.min(request.progressSeconds(), durationSeconds);
        boolean reachedCompletion = (long) progressSeconds * 100L >= (long) durationSeconds
                * interactionWatchProperties.completionThresholdPercent();

        // 事务内按接收时间顺序条件更新分集进度并同步刷新番剧最近观看历史
        Boolean actualCompletion = transactionTemplate.execute(status -> {
            Boolean completed = episodeProgressMapper.upsert(
                    userId, episodeId, animeId, progressSeconds, durationSeconds, reachedCompletion, watchedAt);
            if (completed != null) {
                watchHistoryMapper.upsert(
                        userId, animeId, episodeId, progressSeconds, durationSeconds, completed, watchedAt);
            }
            return completed;
        });

        // 若因已有更新记录跳过本次写入，回查并返回当前最新进度
        if (actualCompletion == null) {
            EpisodeProgressVO current = getEpisodeProgress(userId, episodeId);
            if (current != null) {
                return current;
            }
        }

        // 组装并返回更新后的分集播放进度视图
        return EpisodeProgressVO.builder()
                .episodeId(String.valueOf(episodeId))
                .animeId(String.valueOf(animeId))
                .progressSeconds(progressSeconds)
                .durationSeconds(durationSeconds)
                .completed(Boolean.TRUE.equals(actualCompletion))
                .watchedAt(watchedAt)
                .build();
    }

    /**
     * 查询当前用户指定分集的播放进度
     *
     * @param userId    用户 ID
     * @param episodeId 分集 ID
     * @return 分集播放进度视图，未观看过时返回 null
     */
    @Override
    public EpisodeProgressVO getEpisodeProgress(Long userId, Long episodeId) {
        // 查询用户在该分集的播放进度记录并转换为视图对象
        EpisodeProgress progress = episodeProgressMapper.selectOne(new LambdaQueryWrapper<EpisodeProgress>()
                .eq(EpisodeProgress::getUserId, userId)
                .eq(EpisodeProgress::getEpisodeId, episodeId));
        return progress == null ? null : EpisodeProgressVO.of(progress);
    }

    /**
     * 查询当前用户在指定番剧下的全部分集播放进度
     *
     * @param userId  用户 ID
     * @param animeId 番剧 ID
     * @return 分集播放进度视图列表
     */
    @Override
    public List<EpisodeProgressVO> listAnimeProgresses(Long userId, Long animeId) {
        // 按最近观看时间与分集 ID 倒序查询该番剧下的全部分集进度
        List<EpisodeProgress> progresses = episodeProgressMapper.selectList(new LambdaQueryWrapper<EpisodeProgress>()
                .eq(EpisodeProgress::getUserId, userId)
                .eq(EpisodeProgress::getAnimeId, animeId)
                .orderByDesc(EpisodeProgress::getWatchedAt)
                .orderByDesc(EpisodeProgress::getEpisodeId));
        return progresses.stream().map(EpisodeProgressVO::of).toList();
    }
}
