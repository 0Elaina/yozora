package com.nep.yozora.anime.catalog.service.impl;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.nep.yozora.anime.api.constants.AnimeApiCode;
import com.nep.yozora.anime.catalog.constants.CatalogRedisConstants;
import com.nep.yozora.anime.catalog.mapper.AnimeMapper;
import com.nep.yozora.anime.catalog.model.dto.BatchUpdateAnimePublishStatusRequest;
import com.nep.yozora.anime.catalog.model.dto.UpdateAnimePublishStatusRequest;
import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.anime.catalog.model.enums.PublishStatus;
import com.nep.yozora.anime.catalog.service.AnimePublishService;
import com.nep.yozora.anime.common.mq.AnimeEventPublisher;
import com.nep.yozora.anime.episode.service.EpisodeLifecycleService;
import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.redis.helper.RedisHelper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class AnimePublishServiceImpl implements AnimePublishService {

    private final AnimeMapper animeMapper;
    private final RedisHelper redisHelper;
    private final EpisodeLifecycleService episodeLifecycleService;
    private final AnimeEventPublisher animeEventPublisher;
    private final TransactionTemplate transactionTemplate;

    /**
     * 更新单个番剧上下架状态
     *
     * @param animeId 番剧 ID
     * @param request 上下架状态更新请求参数
     */
    @Override
    public void updatePublishStatus(Long animeId, UpdateAnimePublishStatusRequest request) {
        updatePublishStatuses(List.of(animeId), request.publishStatus(), true);
    }

    /**
     * 批量更新番剧上下架状态
     *
     * @param request 批量上下架状态更新请求参数
     */
    @Override
    public void batchUpdatePublishStatus(BatchUpdateAnimePublishStatusRequest request) {
        updatePublishStatuses(request.animeIds(), request.publishStatus(), false);
    }

    /**
     * 按 ID 集合更新番剧上下架状态并在发生变更时清理公开缓存
     *
     * @param animeIds      目标番剧 ID 列表
     * @param targetStatus  目标上下架状态
     * @param requireExists 是否要求目标番剧必须存在，单条为 true，批量幂等跳过为 false
     */
    private void updatePublishStatuses(List<Long> animeIds, PublishStatus targetStatus, boolean requireExists) {
        // 校验目标发布状态是否允许通过上下架接口流转
        if (!targetStatus.isManageableTarget()) {
            throw new BusinessException(AnimeApiCode.ANIME_PUBLISH_STATUS_INVALID);
        }

        // 去重并按主键升序排列，与编辑/删除保持一致加锁顺序以规避死锁
        List<Long> distinctIds = animeIds.stream().distinct().sorted().toList();

        // 在事务内批量行锁目标番剧，基于锁内最新快照校验存在性与封面后更新状态并同步写入 Outbox 变更事件
        List<Long> changedIds = transactionTemplate.execute(status -> {
            List<Anime> targets = animeMapper.selectActiveByIdsForUpdate(distinctIds);
            if (requireExists && targets.isEmpty()) {
                throw new BusinessException(AnimeApiCode.ANIME_NOT_FOUND);
            }
            List<Anime> toChange = targets.stream()
                    .filter(anime -> anime.getPublishStatus() != targetStatus)
                    .toList();
            if (toChange.isEmpty()) {
                return List.of();
            }
            if (targetStatus == PublishStatus.PUBLISHED) {
                boolean missingCover = toChange.stream()
                        .anyMatch(anime -> anime.getCoverFileId() == null
                                && !StringUtils.hasText(anime.getCoverObjectKey()));
                if (missingCover) {
                    throw new BusinessException(AnimeApiCode.ANIME_COVER_REQUIRED);
                }
            }

            List<Long> idsToUpdate = toChange.stream().map(Anime::getId).toList();
            int count = animeMapper.update(null, new LambdaUpdateWrapper<Anime>()
                    .in(Anime::getId, idsToUpdate)
                    .isNull(Anime::getDeletedAt)
                    .ne(Anime::getPublishStatus, targetStatus)
                    .set(Anime::getPublishStatus, targetStatus)
                    .set(Anime::getUpdatedAt, TimeUtils.utcNow()));
            if (count > 0) {
                animeEventPublisher.publishAnimeChanged(idsToUpdate);
                return idsToUpdate;
            }
            return List.of();
        });

        List<Long> effectiveChangedIds = changedIds != null ? changedIds : List.of();
        if (!effectiveChangedIds.isEmpty()) {
            redisHelper.delete(CatalogRedisConstants.publicKeys(effectiveChangedIds));
            // 番剧下架时同步清理关联剧集的公开缓存
            if (targetStatus == PublishStatus.OFFLINE) {
                episodeLifecycleService.evictPublicCachesForOfflineAnimes(effectiveChangedIds);
            }
        }
        log.info("管理端更新番剧上下架状态完成: operatorId={}, requestedCount={}, updatedCount={}, targetStatus={}",
                AuthContext.currentAccountId(), distinctIds.size(), effectiveChangedIds.size(), targetStatus);
    }
}
