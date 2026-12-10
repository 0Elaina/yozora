package com.nep.yozora.anime.catalog.service.impl;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.nep.yozora.anime.api.constants.AnimeApiCode;
import com.nep.yozora.anime.catalog.constants.CatalogRedisConstants;
import com.nep.yozora.anime.catalog.mapper.AnimeMapper;
import com.nep.yozora.anime.catalog.model.dto.BatchUpdateAnimePublishStatusRequest;
import com.nep.yozora.anime.catalog.model.dto.UpdateAnimePublishStatusRequest;
import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.anime.catalog.model.enums.PublishStatus;
import com.nep.yozora.anime.catalog.service.AnimePublishService;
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

    /**
     * 更新单个番剧上下架状态
     *
     * @param animeId 番剧 ID
     * @param request 上下架状态更新请求参数
     */
    @Override
    public void updatePublishStatus(Long animeId, UpdateAnimePublishStatusRequest request) {
        // 校验目标发布状态及番剧有效性
        PublishStatus targetStatus = request.publishStatus();
        if (!targetStatus.isManageableTarget()) {
            throw new BusinessException(AnimeApiCode.ANIME_PUBLISH_STATUS_INVALID);
        }

        Anime anime = animeMapper.selectOne(new LambdaQueryWrapper<Anime>()
                .eq(Anime::getId, animeId)
                .isNull(Anime::getDeletedAt));
        if (anime == null) {
            throw new BusinessException(AnimeApiCode.ANIME_NOT_FOUND);
        }

        // 状态未变化时直接跳过更新
        if (anime.getPublishStatus() == targetStatus) {
            log.debug("番剧上下架状态未发生变化，跳过更新: animeId={}, status={}", animeId, targetStatus);
            return;
        }

        // 上架前校验番剧封面图是否完整
        if (targetStatus == PublishStatus.PUBLISHED &&
                anime.getCoverFileId() == null &&
                !StringUtils.hasText(anime.getCoverObjectKey())) {
            throw new BusinessException(AnimeApiCode.ANIME_COVER_REQUIRED);
        }

        // 更新发布状态并清理公开缓存（放送日历与详情）
        animeMapper.update(null, new LambdaUpdateWrapper<Anime>()
                .eq(Anime::getId, animeId)
                .isNull(Anime::getDeletedAt)
                .set(Anime::getPublishStatus, targetStatus)
                .set(Anime::getUpdatedAt, TimeUtils.utcNow()));
        redisHelper.delete(CatalogRedisConstants.publicKeys(animeId));
        log.info("管理端更新番剧上下架状态成功: operatorId={}, animeId={}, oldStatus={}, newStatus={}",
                AuthContext.currentAccountId(), animeId, anime.getPublishStatus(), targetStatus);
    }

    /**
     * 批量更新番剧上下架状态
     *
     * @param request 批量上下架状态更新请求参数
     */
    @Override
    public void batchUpdatePublishStatus(BatchUpdateAnimePublishStatusRequest request) {
        // 校验目标发布状态有效性
        PublishStatus targetStatus = request.publishStatus();
        if (!targetStatus.isManageableTarget()) {
            throw new BusinessException(AnimeApiCode.ANIME_PUBLISH_STATUS_INVALID);
        }

        // 上架前校验所有目标番剧均已配置封面图
        List<Long> distinctIds = request.animeIds().stream().distinct().toList();
        if (targetStatus == PublishStatus.PUBLISHED) {
            boolean missingCover = animeMapper.exists(new LambdaQueryWrapper<Anime>()
                    .in(Anime::getId, distinctIds)
                    .isNull(Anime::getDeletedAt)
                    .isNull(Anime::getCoverFileId)
                    .and(w -> w.isNull(Anime::getCoverObjectKey).or().eq(Anime::getCoverObjectKey, "")));
            if (missingCover) {
                throw new BusinessException(AnimeApiCode.ANIME_COVER_REQUIRED);
            }
        }

        // 批量更新状态并清理相关公共缓存
        int updated = animeMapper.update(null, new LambdaUpdateWrapper<Anime>()
                .in(Anime::getId, distinctIds)
                .isNull(Anime::getDeletedAt)
                .ne(Anime::getPublishStatus, targetStatus)
                .set(Anime::getPublishStatus, targetStatus)
                .set(Anime::getUpdatedAt, TimeUtils.utcNow()));
        if (updated > 0) {
            redisHelper.delete(CatalogRedisConstants.publicKeys(distinctIds));
        }
        log.info("管理端批量更新番剧上下架状态完成: operatorId={}, requestedCount={}, updatedCount={}, targetStatus={}",
                AuthContext.currentAccountId(), distinctIds.size(), updated, targetStatus);
    }
}
