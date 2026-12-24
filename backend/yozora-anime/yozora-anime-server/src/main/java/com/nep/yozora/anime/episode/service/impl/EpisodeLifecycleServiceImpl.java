package com.nep.yozora.anime.episode.service.impl;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.nep.yozora.anime.api.constants.AnimeApiCode;
import com.nep.yozora.anime.common.event.EpisodesDeletedEvent;
import com.nep.yozora.anime.common.mq.AnimeEventPublisher;
import com.nep.yozora.anime.episode.mapper.EpisodeMapper;
import com.nep.yozora.anime.episode.model.dto.BatchDeleteEpisodesRequest;
import com.nep.yozora.anime.episode.model.dto.BatchUpdateEpisodePublishStatusRequest;
import com.nep.yozora.anime.episode.model.dto.UpdateEpisodePublishStatusRequest;
import com.nep.yozora.anime.episode.model.entity.Episode;
import com.nep.yozora.anime.episode.model.enums.EpisodePublishStatus;
import com.nep.yozora.anime.api.model.enums.EpisodeType;
import com.nep.yozora.anime.episode.service.EpisodeLifecycleService;
import com.nep.yozora.anime.episode.service.EpisodeVideoManageService;
import com.nep.yozora.anime.episode.support.EpisodeCacheHelper;
import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.utils.TimeUtils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class EpisodeLifecycleServiceImpl implements EpisodeLifecycleService {
    private final EpisodeMapper episodeMapper;
    private final EpisodeCacheHelper episodeCacheHelper;
    private final EpisodeVideoManageService episodeVideoManageService;
    private final TransactionTemplate transactionTemplate;
    private final AnimeEventPublisher animeEventPublisher;
    private final ApplicationEventPublisher applicationEventPublisher;

    /**
     * 更新单个剧集的发布状态
     *
     * @param episodeId 剧集ID
     * @param request   更新剧集发布状态请求参数
     */
    @Override
    public void updatePublishStatus(Long episodeId, UpdateEpisodePublishStatusRequest request) {
        // 复用批量更新逻辑并要求目标剧集必须存在
        updatePublishStatuses(List.of(episodeId), request.publishStatus(), true);
    }

    /**
     * 批量更新剧集的发布状态
     *
     * @param request 批量更新剧集发布状态请求参数
     */
    @Override
    public void batchUpdatePublishStatuses(BatchUpdateEpisodePublishStatusRequest request) {
        // 复用批量更新逻辑并要求目标剧集必须存在
        updatePublishStatuses(request.episodeIds(), request.publishStatus(), false);
    }

    /**
     * 逻辑删除单个剧集
     *
     * @param episodeId 剧集ID
     */
    @Override
    public void deleteEpisode(Long episodeId) {
        // 复用批量删除逻辑并要求目标剧集必须存在
        deleteEpisodesByIds(List.of(episodeId), true);
    }

    /**
     * 批量逻辑删除剧集
     *
     * @param request 批量删除剧集请求参数
     */
    @Override
    public void batchDeleteEpisodes(BatchDeleteEpisodesRequest request) {
        // 复用批量删除逻辑，忽略不存在的剧集ID
        deleteEpisodesByIds(request.episodeIds(), false);
    }

    /**
     * 按番剧ID集合级联逻辑删除关联剧集
     *
     * @param animeIds  番剧ID集合
     * @param deletedAt 删除时间
     * @return 被级联删除的剧集ID列表
     */
    @Override
    public List<Long> cascadeDeleteByAnimeIds(Collection<Long> animeIds, OffsetDateTime deletedAt) {
        // 番剧ID集合为空时直接返回空列表
        if (animeIds == null || animeIds.isEmpty()) {
            return List.of();
        }

        // 查询关联番剧下未删除的剧集ID列表
        List<Long> episodeIds = episodeMapper.selectList(new LambdaQueryWrapper<Episode>()
                .select(Episode::getId)
                .in(Episode::getAnimeId, animeIds)
                .isNull(Episode::getDeletedAt))
                .stream()
                .map(Episode::getId)
                .toList();

        if (episodeIds.isEmpty()) {
            return List.of();
        }

        // 批量执行逻辑删除并更新时间戳
        episodeMapper.update(null, new LambdaUpdateWrapper<Episode>()
                .in(Episode::getId, episodeIds)
                .isNull(Episode::getDeletedAt)
                .set(Episode::getDeletedAt, deletedAt)
                .set(Episode::getActiveVideoId, null)
                .set(Episode::getUpdatedAt, deletedAt));
        episodeVideoManageService.retireVideosByEpisodeIds(episodeIds, deletedAt);

        return episodeIds;
    }

    /**
     * 清理指定番剧及剧集的关联缓存
     *
     * @param animeIds   番剧ID集合
     * @param episodeIds 剧集ID集合
     */
    @Override
    public void evictCachesForAnimes(Collection<Long> animeIds, Collection<Long> episodeIds) {
        // 批量清理番剧剧集列表及剧集详情缓存
        episodeCacheHelper.evictByAnimes(animeIds, episodeIds, false);
    }

    /**
     * 清理下架番剧关联的公开剧集缓存
     *
     * @param animeIds 下架番剧ID集合
     */
    @Override
    public void evictPublicCachesForOfflineAnimes(Collection<Long> animeIds) {
        // 番剧ID集合为空时直接返回
        if (animeIds == null || animeIds.isEmpty()) {
            return;
        }

        // 查询下架番剧下未删除且已发布的剧集ID列表
        List<Long> publishedEpisodeIds = episodeMapper.selectList(new LambdaQueryWrapper<Episode>()
                .select(Episode::getId)
                .in(Episode::getAnimeId, animeIds)
                .isNull(Episode::getDeletedAt)
                .eq(Episode::getPublishStatus, EpisodePublishStatus.PUBLISHED))
                .stream()
                .map(Episode::getId)
                .toList();

        // 批量清理对应番剧的剧集列表及详情缓存
        episodeCacheHelper.evictByAnimes(animeIds, publishedEpisodeIds, false);
    }

    /**
     * 批量更新剧集的发布状态
     *
     * @param episodeIds    剧集ID列表
     * @param targetStatus  目标发布状态
     * @param requireExists 是否要求目标剧集必须存在
     */
    private void updatePublishStatuses(
            List<Long> episodeIds,
            EpisodePublishStatus targetStatus,
            boolean requireExists) {
        // 校验目标发布状态是否允许管理端直接切换
        if (!targetStatus.isManageableTarget()) {
            throw new BusinessException(AnimeApiCode.EPISODE_PUBLISH_STATUS_INVALID);
        }
        List<Long> distinctIds = episodeIds.stream().distinct().toList();

        // 查询未删除的目标剧集，不存在时按配置抛异常或直接返回
        List<Episode> targets = episodeMapper.selectList(new LambdaQueryWrapper<Episode>()
                .select(Episode::getId, Episode::getAnimeId, Episode::getEpisodeType, Episode::getPublishStatus)
                .in(Episode::getId, distinctIds)
                .isNull(Episode::getDeletedAt));
        if (targets.isEmpty()) {
            if (requireExists) {
                throw new BusinessException(AnimeApiCode.EPISODE_NOT_FOUND);
            }
            return;
        }

        // 筛选出当前状态与目标状态不一致的剧集，在事务内更新并同步写入正片数变更番剧的 Outbox 事件
        List<Episode> toChange = targets.stream().filter(ep -> ep.getPublishStatus() != targetStatus).toList();
        int updated = 0;
        if (!toChange.isEmpty()) {
            List<Long> changedIds = toChange.stream().map(Episode::getId).toList();
            List<Long> affectedAnimeIds = toChange.stream().map(Episode::getAnimeId).distinct().toList();
            boolean hasMainChanged = toChange.stream().anyMatch(ep -> ep.getEpisodeType() == EpisodeType.MAIN);
            List<Long> mainAffectedAnimeIds = hasMainChanged
                    ? toChange.stream()
                            .filter(ep -> ep.getEpisodeType() == EpisodeType.MAIN)
                            .map(Episode::getAnimeId)
                            .distinct()
                            .toList()
                    : List.of();

            Integer updatedResult = transactionTemplate.execute(status -> {
                int count = episodeMapper.update(null, new LambdaUpdateWrapper<Episode>()
                        .in(Episode::getId, changedIds)
                        .isNull(Episode::getDeletedAt)
                        .ne(Episode::getPublishStatus, targetStatus)
                        .set(Episode::getPublishStatus, targetStatus)
                        .set(Episode::getUpdatedAt, TimeUtils.utcNow()));
                if (count > 0 && !mainAffectedAnimeIds.isEmpty()) {
                    animeEventPublisher.publishAnimeChanged(mainAffectedAnimeIds);
                }
                return count;
            });
            updated = updatedResult != null ? updatedResult : 0;

            // 事务提交后清理关联番剧及剧集公开缓存
            if (updated > 0) {
                episodeCacheHelper.evictByAnimes(affectedAnimeIds, changedIds, hasMainChanged);
            }
        }

        log.info("管理端更新分集上下架状态完成: operatorId={}, requestedCount={}, updatedCount={}, targetStatus={}",
                AuthContext.currentAccountId(), distinctIds.size(), updated, targetStatus);
    }

    /**
     * 按剧集ID列表批量逻辑删除剧集
     *
     * @param episodeIds    剧集ID列表
     * @param requireExists 是否要求目标剧集必须存在
     */
    private void deleteEpisodesByIds(List<Long> episodeIds, boolean requireExists) {
        // 对剧集ID去重并查询未删除的目标记录
        List<Long> distinctIds = episodeIds.stream().distinct().toList();
        List<Episode> targets = episodeMapper.selectList(new LambdaQueryWrapper<Episode>()
                .select(Episode::getId, Episode::getPublishStatus)
                .in(Episode::getId, distinctIds)
                .isNull(Episode::getDeletedAt));
        if (targets.isEmpty()) {
            if (requireExists) {
                throw new BusinessException(AnimeApiCode.EPISODE_NOT_FOUND);
            }
            return;
        }

        // 已发布的剧集不允许直接删除
        if (targets.stream().anyMatch(ep -> ep.getPublishStatus() == EpisodePublishStatus.PUBLISHED)) {
            throw new BusinessException(AnimeApiCode.EPISODE_DELETE_FORBIDDEN);
        }

        // 执行批量逻辑删除并更新时间戳
        List<Long> targetIds = targets.stream().map(Episode::getId).toList();
        OffsetDateTime now = TimeUtils.utcNow();

        int deleted = transactionTemplate.execute(status -> {
            int updated = episodeMapper.update(null, new LambdaUpdateWrapper<Episode>()
                    .in(Episode::getId, targetIds)
                    .isNull(Episode::getDeletedAt)
                    .set(Episode::getDeletedAt, now)
                    .set(Episode::getActiveVideoId, null)
                    .set(Episode::getUpdatedAt, now));
            episodeVideoManageService.retireVideosByEpisodeIds(targetIds, now);
            applicationEventPublisher.publishEvent(new EpisodesDeletedEvent(targetIds));
            return updated;
        });

        log.info("管理端逻辑删除分集完成: operatorId={}, requestedCount={}, deletedCount={}",
                AuthContext.currentAccountId(), distinctIds.size(), deleted);
    }

}
