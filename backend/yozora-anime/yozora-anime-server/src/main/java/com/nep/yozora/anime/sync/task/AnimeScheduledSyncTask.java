package com.nep.yozora.anime.sync.task;

import java.util.List;
import java.util.UUID;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.nep.yozora.anime.common.config.properties.AnimeSyncProperties;
import com.nep.yozora.anime.sync.constants.SyncRedisConstants;
import com.nep.yozora.anime.sync.mapper.AnimeExternalMappingMapper;
import com.nep.yozora.anime.sync.model.dto.SyncAnimeRequest;
import com.nep.yozora.anime.sync.model.entity.AnimeExternalMapping;
import com.nep.yozora.anime.sync.model.enums.ExternalSource;
import com.nep.yozora.anime.sync.model.enums.SyncMode;
import com.nep.yozora.anime.sync.service.AnimeSyncCoreService;
import com.nep.yozora.common.redis.helper.RedisHelper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 番剧外部数据源定时追更任务
 * 仅扫描已关联、开启自动追更且仍未完结的番剧，直接复用单部同步与外部适配器内置限流器，不维护额外任务状态机
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AnimeScheduledSyncTask {

    private final AnimeSyncProperties syncProperties;
    private final AnimeExternalMappingMapper externalMappingMapper;
    private final AnimeSyncCoreService syncCoreService;
    private final RedisHelper redisHelper;

    @Scheduled(cron = "${yozora.anime.sync.scheduled.cron:0 0 4 * * ?}")
    public void run() {
        if (!syncProperties.scheduled().enabled()) {
            return;
        }
        String lockToken = UUID.randomUUID().toString();
        if (!redisHelper.setIfAbsent(
                SyncRedisConstants.SCHEDULED_SYNC_LOCK_KEY,
                lockToken,
                syncProperties.scheduled().lockTtl())) {
            log.debug("定时追更互斥锁被占用，跳过本轮调度");
            return;
        }

        try {
            List<AnimeExternalMapping> targets = externalMappingMapper.selectScheduledSyncTargets(
                    ExternalSource.BANGUMI, syncProperties.scheduled().batchSize());
            if (targets.isEmpty()) {
                return;
            }

            int succeeded = 0;
            int failed = 0;
            SyncAnimeRequest request = new SyncAnimeRequest(
                    ExternalSource.BANGUMI, SyncMode.FILL_MISSING, true, false);
            for (AnimeExternalMapping target : targets) {
                try {
                    syncCoreService.syncAnime(target.getAnimeId(), request, 0L);
                    succeeded++;
                } catch (RuntimeException ex) {
                    failed++;
                    log.warn("定时追更单部番剧失败: animeId={}, externalId={}, reason={}",
                            target.getAnimeId(), target.getExternalId(), ex.getMessage());
                }
            }
            log.info("番剧定时追更完成: total={}, succeeded={}, failed={}", targets.size(), succeeded, failed);
        } finally {
            redisHelper.deleteIfEquals(SyncRedisConstants.SCHEDULED_SYNC_LOCK_KEY, lockToken);
        }
    }
}
