package com.nep.yozora.anime.sync.service.impl;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.nep.yozora.anime.api.constants.AnimeApiCode;
import com.nep.yozora.anime.api.model.enums.BroadcastStatus;
import com.nep.yozora.anime.catalog.mapper.AnimeMapper;
import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.anime.common.config.properties.AnimeSyncProperties;
import com.nep.yozora.anime.sync.constants.SyncRedisConstants;
import com.nep.yozora.anime.sync.mapper.AnimeExternalMappingMapper;
import com.nep.yozora.anime.sync.mapper.AnimeSyncJobMapper;
import com.nep.yozora.anime.sync.model.dto.BatchImportAnimeRequest;
import com.nep.yozora.anime.sync.model.dto.BatchSyncAnimeRequest;
import com.nep.yozora.anime.sync.model.dto.ImportAnimeRequest;
import com.nep.yozora.anime.sync.model.dto.SyncAnimeRequest;
import com.nep.yozora.anime.sync.model.dto.SyncJobPageQuery;
import com.nep.yozora.anime.sync.model.entity.AnimeExternalMapping;
import com.nep.yozora.anime.sync.model.entity.AnimeSyncJob;
import com.nep.yozora.anime.sync.model.entity.AnimeSyncJobItemResult;
import com.nep.yozora.anime.sync.model.enums.ExternalSource;
import com.nep.yozora.anime.sync.model.enums.SyncItemStatus;
import com.nep.yozora.anime.sync.model.enums.SyncJobStatus;
import com.nep.yozora.anime.sync.model.enums.SyncJobType;
import com.nep.yozora.anime.sync.model.enums.SyncMode;
import com.nep.yozora.anime.sync.model.enums.SyncTriggerSource;
import com.nep.yozora.anime.sync.model.vo.AnimeSyncJobDetailVO;
import com.nep.yozora.anime.sync.model.vo.AnimeSyncJobVO;
import com.nep.yozora.anime.sync.model.vo.AnimeSyncResultVO;
import com.nep.yozora.anime.sync.service.AnimeSyncCoreService;
import com.nep.yozora.anime.sync.service.AnimeSyncJobService;
import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.mybatis.handler.PgJsonbTypeHandler;
import com.nep.yozora.common.mybatis.utils.PageUtils;
import com.nep.yozora.common.redis.helper.RedisHelper;

import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class AnimeSyncJobServiceImpl implements AnimeSyncJobService {

    private final AnimeSyncCoreService syncCoreService;
    private final AnimeSyncJobMapper syncJobMapper;
    private final AnimeExternalMappingMapper externalMappingMapper;
    private final AnimeMapper animeMapper;
    private final RedisHelper redisHelper;
    private final AnimeSyncProperties syncProperties;

    private final ExecutorService syncExecutor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "anime-sync-worker");
        thread.setDaemon(true);
        return thread;
    });

    @PreDestroy
    void shutdownExecutor() {
        syncExecutor.shutdownNow();
    }

    @Override
    public AnimeSyncJobVO submitBatchImport(BatchImportAnimeRequest request) {
        List<String> externalIds = request.externalIds().stream()
                .filter(StringUtils::hasText)
                .map(String::strip)
                .distinct()
                .toList();
        if (externalIds.isEmpty()) {
            throw new BusinessException(ApiCode.BAD_REQUEST, "外部番剧 ID 列表不能为空");
        }
        if (externalIds.size() > syncProperties.maxBatchSize()) {
            throw new BusinessException(ApiCode.BAD_REQUEST,
                    "单次批量导入不能超过 " + syncProperties.maxBatchSize() + " 部番剧");
        }

        ExternalSource source = request.resolvedSource();
        Long operatorId = AuthContext.currentAccountId();
        String lockToken = acquireJobLockOrThrow();

        AnimeSyncJob job = createPendingJob(
                SyncJobType.BATCH_IMPORT, source, SyncTriggerSource.MANUAL,
                SyncMode.FILL_MISSING, externalIds.size(), operatorId, lockToken);

        submitAsync(job.getId(), lockToken, () -> executeBatchImport(job.getId(), request, externalIds, operatorId));
        return AnimeSyncJobVO.of(job);
    }

    @Override
    public AnimeSyncJobVO submitBatchSync(BatchSyncAnimeRequest request) {
        List<Long> animeIds = request.animeIds().stream()
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (animeIds.isEmpty()) {
            throw new BusinessException(ApiCode.BAD_REQUEST, "番剧 ID 列表不能为空");
        }
        if (animeIds.size() > syncProperties.maxBatchSize()) {
            throw new BusinessException(ApiCode.BAD_REQUEST,
                    "单次批量同步不能超过 " + syncProperties.maxBatchSize() + " 部番剧");
        }

        ExternalSource source = request.resolvedSource();
        SyncMode syncMode = request.resolvedSyncMode();
        Long operatorId = AuthContext.currentAccountId();
        String lockToken = acquireJobLockOrThrow();

        AnimeSyncJob job = createPendingJob(
                SyncJobType.BATCH_SYNC, source, SyncTriggerSource.MANUAL,
                syncMode, animeIds.size(), operatorId, lockToken);

        submitAsync(job.getId(), lockToken, () -> executeBatchSync(
                job.getId(), source, animeIds, syncMode,
                request.resolvedSyncEpisodes(), request.resolvedReplaceCover(), operatorId));
        return AnimeSyncJobVO.of(job);
    }

    @Override
    public void runScheduledSync() {
        String lockToken = UUID.randomUUID().toString();
        if (!redisHelper.setIfAbsent(SyncRedisConstants.SYNC_JOB_LOCK_KEY, lockToken, syncProperties.jobLockTtl())) {
            log.debug("已有同步任务持有互斥锁，跳过本次定时追更");
            return;
        }

        try {
            List<AnimeExternalMapping> targets = selectScheduledTargets();
            if (targets.isEmpty()) {
                log.debug("当前无需要定时追更的未完结外部关联番剧");
                return;
            }

            List<Long> animeIds = targets.stream().map(AnimeExternalMapping::getAnimeId).toList();
            AnimeSyncJob job = buildPendingJobEntity(
                    SyncJobType.SCHEDULED_SYNC, ExternalSource.BANGUMI, SyncTriggerSource.SCHEDULED,
                    SyncMode.FILL_MISSING, animeIds.size(), null);
            syncJobMapper.insert(job);

            executeBatchSync(job.getId(), ExternalSource.BANGUMI, animeIds, SyncMode.FILL_MISSING, true, false, 0L);
        } finally {
            releaseLockQuietly(lockToken);
        }
    }

    @Override
    public PageResult<AnimeSyncJobVO> pageJobs(SyncJobPageQuery query) {
        LambdaQueryWrapper<AnimeSyncJob> wrapper = new LambdaQueryWrapper<AnimeSyncJob>()
                .eq(query.getJobType() != null, AnimeSyncJob::getJobType, query.getJobType())
                .eq(query.getTriggerSource() != null, AnimeSyncJob::getTriggerSource, query.getTriggerSource())
                .eq(query.getStatus() != null, AnimeSyncJob::getStatus, query.getStatus())
                .orderByDesc(AnimeSyncJob::getCreatedAt)
                .orderByDesc(AnimeSyncJob::getId);

        Page<AnimeSyncJob> page = syncJobMapper.selectPage(PageUtils.toPage(query), wrapper);
        return PageUtils.of(page, AnimeSyncJobVO::of);
    }

    @Override
    public AnimeSyncJobDetailVO getJobDetail(Long jobId) {
        AnimeSyncJob job = syncJobMapper.selectById(jobId);
        if (job == null) {
            throw new BusinessException(AnimeApiCode.SYNC_JOB_NOT_FOUND);
        }
        return AnimeSyncJobDetailVO.of(job);
    }

    private String acquireJobLockOrThrow() {
        String lockToken = UUID.randomUUID().toString();
        boolean acquired = redisHelper.setIfAbsent(
                SyncRedisConstants.SYNC_JOB_LOCK_KEY, lockToken, syncProperties.jobLockTtl());
        if (!acquired) {
            throw new BusinessException(AnimeApiCode.SYNC_JOB_ALREADY_RUNNING);
        }
        return lockToken;
    }

    private AnimeSyncJob createPendingJob(
            SyncJobType jobType,
            ExternalSource source,
            SyncTriggerSource triggerSource,
            SyncMode syncMode,
            int totalCount,
            Long operatorId,
            String lockToken) {
        AnimeSyncJob job = buildPendingJobEntity(jobType, source, triggerSource, syncMode, totalCount, operatorId);
        try {
            syncJobMapper.insert(job);
            return job;
        } catch (RuntimeException ex) {
            releaseLockQuietly(lockToken);
            throw ex;
        }
    }

    private AnimeSyncJob buildPendingJobEntity(
            SyncJobType jobType,
            ExternalSource source,
            SyncTriggerSource triggerSource,
            SyncMode syncMode,
            int totalCount,
            Long operatorId) {
        AnimeSyncJob job = new AnimeSyncJob();
        job.setJobType(jobType);
        job.setSource(source);
        job.setTriggerSource(triggerSource);
        job.setSyncMode(syncMode);
        job.setStatus(SyncJobStatus.PENDING);
        job.setTotalCount(totalCount);
        job.setProcessedCount(0);
        job.setSucceededCount(0);
        job.setFailedCount(0);
        job.setSkippedCount(0);
        job.setResults(List.of());
        job.setOperatorId(operatorId);
        return job;
    }

    private void submitAsync(Long jobId, String lockToken, Runnable action) {
        try {
            syncExecutor.execute(() -> {
                try {
                    action.run();
                } catch (RuntimeException ex) {
                    log.error("异步番剧同步任务发生未预期异常: jobId={}", jobId, ex);
                    markJobFailedQuietly(jobId, ex.getMessage());
                } finally {
                    releaseLockQuietly(lockToken);
                }
            });
        } catch (RuntimeException ex) {
            markJobFailedQuietly(jobId, "提交异步同步任务失败: " + ex.getMessage());
            releaseLockQuietly(lockToken);
            throw new BusinessException(ApiCode.SERVICE_UNAVAILABLE, "提交异步同步任务失败，请稍后重试", ex);
        }
    }

    private void executeBatchImport(
            Long jobId,
            BatchImportAnimeRequest request,
            List<String> externalIds,
            Long operatorId) {
        markJobRunning(jobId);
        List<AnimeSyncJobItemResult> results = new ArrayList<>(externalIds.size());
        int succeeded = 0;
        int failed = 0;
        int skipped = 0;

        for (int i = 0; i < externalIds.size(); i++) {
            String externalId = externalIds.get(i);
            if (i > 0) {
                throttleQuietly();
            }
            try {
                AnimeSyncResultVO itemResult = syncCoreService.importAnime(
                        new ImportAnimeRequest(
                                request.resolvedSource(),
                                externalId,
                                request.categoryId(),
                                request.resolvedSyncEpisodes(),
                                request.resolvedAutoCreateTags(),
                                request.resolvedAutoSyncEnabled()),
                        operatorId);
                succeeded++;
                results.add(AnimeSyncJobItemResult.builder()
                        .externalId(itemResult.externalId())
                        .animeId(itemResult.animeId())
                        .title(itemResult.title())
                        .status(SyncItemStatus.SUCCEEDED)
                        .episodesAdded(itemResult.episodesAdded())
                        .episodesUpdated(itemResult.episodesUpdated())
                        .coverImported(itemResult.coverImported())
                        .warning(itemResult.warning())
                        .build());
            } catch (BusinessException ex) {
                if (AnimeApiCode.EXTERNAL_ANIME_ALREADY_IMPORTED.code().equals(ex.getApiCode().code())) {
                    skipped++;
                    results.add(AnimeSyncJobItemResult.builder()
                            .externalId(externalId)
                            .status(SyncItemStatus.SKIPPED)
                            .warning("该外部番剧已导入，自动跳过")
                            .build());
                } else {
                    failed++;
                    results.add(AnimeSyncJobItemResult.builder()
                            .externalId(externalId)
                            .status(SyncItemStatus.FAILED)
                            .errorMessage(truncateError(ex.getMessage()))
                            .build());
                }
            } catch (RuntimeException ex) {
                failed++;
                log.warn("批量导入单条番剧异常: jobId={}, externalId={}, reason={}", jobId, externalId, ex.getMessage());
                results.add(AnimeSyncJobItemResult.builder()
                        .externalId(externalId)
                        .status(SyncItemStatus.FAILED)
                        .errorMessage(truncateError(ex.getMessage()))
                        .build());
            }
            updateJobProgress(jobId, results.size(), succeeded, failed, skipped, results);
        }

        finishJob(jobId, results.size(), succeeded, failed, skipped, results);
    }

    private void executeBatchSync(
            Long jobId,
            ExternalSource source,
            List<Long> animeIds,
            SyncMode syncMode,
            boolean syncEpisodes,
            boolean replaceCover,
            Long operatorId) {
        markJobRunning(jobId);
        List<AnimeSyncJobItemResult> results = new ArrayList<>(animeIds.size());
        int succeeded = 0;
        int failed = 0;
        int skipped = 0;

        for (int i = 0; i < animeIds.size(); i++) {
            Long animeId = animeIds.get(i);
            if (i > 0) {
                throttleQuietly();
            }
            try {
                AnimeSyncResultVO itemResult = syncCoreService.syncAnime(
                        animeId,
                        new SyncAnimeRequest(source, syncMode, syncEpisodes, replaceCover),
                        operatorId);
                succeeded++;
                results.add(AnimeSyncJobItemResult.builder()
                        .externalId(itemResult.externalId())
                        .animeId(itemResult.animeId())
                        .title(itemResult.title())
                        .status(SyncItemStatus.SUCCEEDED)
                        .episodesAdded(itemResult.episodesAdded())
                        .episodesUpdated(itemResult.episodesUpdated())
                        .coverImported(itemResult.coverImported())
                        .warning(itemResult.warning())
                        .build());
            } catch (BusinessException ex) {
                String code = ex.getApiCode().code();
                if (AnimeApiCode.ANIME_NOT_FOUND.code().equals(code)
                        || AnimeApiCode.EXTERNAL_MAPPING_NOT_FOUND.code().equals(code)) {
                    skipped++;
                    results.add(AnimeSyncJobItemResult.builder()
                            .animeId(String.valueOf(animeId))
                            .status(SyncItemStatus.SKIPPED)
                            .warning(truncateError(ex.getMessage()))
                            .build());
                } else {
                    failed++;
                    results.add(AnimeSyncJobItemResult.builder()
                            .animeId(String.valueOf(animeId))
                            .status(SyncItemStatus.FAILED)
                            .errorMessage(truncateError(ex.getMessage()))
                            .build());
                }
            } catch (RuntimeException ex) {
                failed++;
                log.warn("批量同步单条番剧异常: jobId={}, animeId={}, reason={}", jobId, animeId, ex.getMessage());
                results.add(AnimeSyncJobItemResult.builder()
                        .animeId(String.valueOf(animeId))
                        .status(SyncItemStatus.FAILED)
                        .errorMessage(truncateError(ex.getMessage()))
                        .build());
            }
            updateJobProgress(jobId, results.size(), succeeded, failed, skipped, results);
        }

        finishJob(jobId, results.size(), succeeded, failed, skipped, results);
    }

    private List<AnimeExternalMapping> selectScheduledTargets() {
        int batchSize = syncProperties.scheduled().batchSize();
        int scanLimit = Math.min(batchSize * 4, 200);
        List<AnimeExternalMapping> candidates = externalMappingMapper.selectList(
                new LambdaQueryWrapper<AnimeExternalMapping>()
                        .eq(AnimeExternalMapping::getSource, ExternalSource.BANGUMI)
                        .eq(AnimeExternalMapping::getAutoSyncEnabled, true)
                        .last("ORDER BY last_synced_at ASC NULLS FIRST, id ASC LIMIT " + scanLimit));
        if (candidates.isEmpty()) {
            return List.of();
        }

        List<Long> candidateAnimeIds = candidates.stream().map(AnimeExternalMapping::getAnimeId).distinct().toList();
        Set<Long> eligibleAnimeIds = animeMapper.selectList(new LambdaQueryWrapper<Anime>()
                .select(Anime::getId)
                .in(Anime::getId, candidateAnimeIds)
                .isNull(Anime::getDeletedAt)
                .in(Anime::getBroadcastStatus, List.of(BroadcastStatus.UPCOMING, BroadcastStatus.AIRING)))
                .stream()
                .map(Anime::getId)
                .collect(Collectors.toSet());
        if (eligibleAnimeIds.isEmpty()) {
            return List.of();
        }

        Map<Long, AnimeExternalMapping> distinctByAnime = candidates.stream()
                .filter(mapping -> eligibleAnimeIds.contains(mapping.getAnimeId()))
                .collect(Collectors.toMap(
                        AnimeExternalMapping::getAnimeId,
                        Function.identity(),
                        (first, second) -> first));
        return candidates.stream()
                .filter(mapping -> distinctByAnime.get(mapping.getAnimeId()) == mapping)
                .limit(batchSize)
                .toList();
    }

    private void markJobRunning(Long jobId) {
        OffsetDateTime now = TimeUtils.utcNow();
        syncJobMapper.update(null, new LambdaUpdateWrapper<AnimeSyncJob>()
                .eq(AnimeSyncJob::getId, jobId)
                .set(AnimeSyncJob::getStatus, SyncJobStatus.RUNNING)
                .set(AnimeSyncJob::getStartedAt, now)
                .set(AnimeSyncJob::getUpdatedAt, now));
    }

    private void updateJobProgress(
            Long jobId,
            int processed,
            int succeeded,
            int failed,
            int skipped,
            List<AnimeSyncJobItemResult> results) {
        OffsetDateTime now = TimeUtils.utcNow();
        syncJobMapper.update(null, new LambdaUpdateWrapper<AnimeSyncJob>()
                .eq(AnimeSyncJob::getId, jobId)
                .set(AnimeSyncJob::getProcessedCount, processed)
                .set(AnimeSyncJob::getSucceededCount, succeeded)
                .set(AnimeSyncJob::getFailedCount, failed)
                .set(AnimeSyncJob::getSkippedCount, skipped)
                .set(AnimeSyncJob::getResults, List.copyOf(results), PgJsonbTypeHandler.MAPPING)
                .set(AnimeSyncJob::getUpdatedAt, now));
    }

    private void finishJob(
            Long jobId,
            int processed,
            int succeeded,
            int failed,
            int skipped,
            List<AnimeSyncJobItemResult> results) {
        SyncJobStatus finalStatus;
        if (failed == 0) {
            finalStatus = SyncJobStatus.SUCCEEDED;
        } else if (succeeded > 0 || skipped > 0) {
            finalStatus = SyncJobStatus.PARTIAL_FAILED;
        } else {
            finalStatus = SyncJobStatus.FAILED;
        }
        String errorSummary = failed > 0 ? "共有 " + failed + " 部番剧同步失败，请查看明细" : null;
        OffsetDateTime now = TimeUtils.utcNow();
        syncJobMapper.update(null, new LambdaUpdateWrapper<AnimeSyncJob>()
                .eq(AnimeSyncJob::getId, jobId)
                .set(AnimeSyncJob::getStatus, finalStatus)
                .set(AnimeSyncJob::getProcessedCount, processed)
                .set(AnimeSyncJob::getSucceededCount, succeeded)
                .set(AnimeSyncJob::getFailedCount, failed)
                .set(AnimeSyncJob::getSkippedCount, skipped)
                .set(AnimeSyncJob::getResults, List.copyOf(results), PgJsonbTypeHandler.MAPPING)
                .set(AnimeSyncJob::getErrorMessage, errorSummary)
                .set(AnimeSyncJob::getFinishedAt, now)
                .set(AnimeSyncJob::getUpdatedAt, now));
        log.info("番剧同步任务结束: jobId={}, status={}, total={}, succeeded={}, skipped={}, failed={}",
                jobId, finalStatus, processed, succeeded, skipped, failed);
    }

    private void markJobFailedQuietly(Long jobId, String reason) {
        try {
            OffsetDateTime now = TimeUtils.utcNow();
            syncJobMapper.update(null, new LambdaUpdateWrapper<AnimeSyncJob>()
                    .eq(AnimeSyncJob::getId, jobId)
                    .set(AnimeSyncJob::getStatus, SyncJobStatus.FAILED)
                    .set(AnimeSyncJob::getErrorMessage, truncateError(reason))
                    .set(AnimeSyncJob::getFinishedAt, now)
                    .set(AnimeSyncJob::getUpdatedAt, now));
        } catch (RuntimeException ex) {
            log.warn("更新同步任务失败状态异常: jobId={}, reason={}", jobId, ex.getMessage());
        }
    }

    private void throttleQuietly() {
        Duration interval = syncProperties.requestInterval();
        if (interval == null || !interval.isPositive()) {
            return;
        }
        try {
            Thread.sleep(interval.toMillis());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private void releaseLockQuietly(String lockToken) {
        try {
            redisHelper.deleteIfEquals(SyncRedisConstants.SYNC_JOB_LOCK_KEY, lockToken);
        } catch (RuntimeException ex) {
            log.warn("释放同步任务互斥锁异常: reason={}", ex.getMessage());
        }
    }

    private String truncateError(String message) {
        if (!StringUtils.hasText(message)) {
            return "未知异常";
        }
        String trimmed = message.strip();
        return trimmed.length() <= 500 ? trimmed : trimmed.substring(0, 500);
    }
}
