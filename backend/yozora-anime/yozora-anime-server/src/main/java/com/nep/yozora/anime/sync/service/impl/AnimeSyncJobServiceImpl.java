package com.nep.yozora.anime.sync.service.impl;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.Executor;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.nep.yozora.anime.api.constants.AnimeApiCode;
import com.nep.yozora.anime.common.config.AnimeAsyncConfig;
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
import com.nep.yozora.anime.sync.provider.AnimeSourceProvider;
import com.nep.yozora.anime.sync.provider.AnimeSourceProviderRegistry;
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

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class AnimeSyncJobServiceImpl implements AnimeSyncJobService {

    private final AnimeSyncCoreService syncCoreService;
    private final AnimeSourceProviderRegistry providerRegistry;
    private final AnimeSyncJobMapper syncJobMapper;
    private final AnimeExternalMappingMapper externalMappingMapper;
    private final RedisHelper redisHelper;
    private final AnimeSyncProperties syncProperties;
    private final Executor syncExecutor;

    public AnimeSyncJobServiceImpl(
            AnimeSyncCoreService syncCoreService,
            AnimeSourceProviderRegistry providerRegistry,
            AnimeSyncJobMapper syncJobMapper,
            AnimeExternalMappingMapper externalMappingMapper,
            RedisHelper redisHelper,
            AnimeSyncProperties syncProperties,
            @Qualifier(AnimeAsyncConfig.SYNC_EXECUTOR) Executor syncExecutor) {
        this.syncCoreService = syncCoreService;
        this.providerRegistry = providerRegistry;
        this.syncJobMapper = syncJobMapper;
        this.externalMappingMapper = externalMappingMapper;
        this.redisHelper = redisHelper;
        this.syncProperties = syncProperties;
        this.syncExecutor = syncExecutor;
    }

    /**
     * 服务启动时收口上次异常退出遗留在 PENDING/RUNNING 状态的同步任务，防止前端永久卡在执行中
     */
    @EventListener(ApplicationReadyEvent.class)
    public void recoverInterruptedJobsOnStartup() {
        try {
            OffsetDateTime now = TimeUtils.utcNow();
            int recovered = syncJobMapper.update(null, new LambdaUpdateWrapper<AnimeSyncJob>()
                    .in(AnimeSyncJob::getStatus, List.of(SyncJobStatus.PENDING, SyncJobStatus.RUNNING))
                    .set(AnimeSyncJob::getStatus, SyncJobStatus.FAILED)
                    .set(AnimeSyncJob::getErrorMessage, "服务重启导致同步任务中断")
                    .set(AnimeSyncJob::getFinishedAt, now)
                    .set(AnimeSyncJob::getUpdatedAt, now));
            if (recovered > 0) {
                log.warn("服务启动已自动收口异常中断的番剧同步任务: recoveredCount={}", recovered);
            }
        } catch (RuntimeException ex) {
            log.warn("启动收口异常中断同步任务失败: {}", ex.getMessage());
        }
    }

    @Override
    public AnimeSyncJobVO submitBatchImport(BatchImportAnimeRequest request) {
        ExternalSource source = request.resolvedSource();
        AnimeSourceProvider provider = providerRegistry.getRequired(source);
        List<String> externalIds = request.externalIds().stream()
                .filter(StringUtils::hasText)
                .map(provider::normalizeExternalId)
                .distinct()
                .toList();
        if (externalIds.isEmpty()) {
            throw new BusinessException(ApiCode.BAD_REQUEST, "外部番剧 ID 列表不能为空");
        }
        if (externalIds.size() > syncProperties.maxBatchSize()) {
            throw new BusinessException(ApiCode.BAD_REQUEST,
                    "单次批量导入不能超过 " + syncProperties.maxBatchSize() + " 部番剧");
        }

        Long operatorId = AuthContext.currentAccountId();
        String lockToken = acquireJobLockOrThrow();

        AnimeSyncJob job = createPendingJob(
                SyncJobType.BATCH_IMPORT, source, SyncTriggerSource.MANUAL,
                SyncMode.FILL_MISSING, externalIds.size(), operatorId, lockToken);

        submitAsync(job.getId(), lockToken, true,
                () -> executeBatchImport(job.getId(), request, externalIds, operatorId));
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

        submitAsync(job.getId(), lockToken, true, () -> executeBatchSync(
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

        // 单 SQL 联表直接筛选未删且处于未开播/连载中的追更目标，避免已完结番剧占满窗口引发饥饿
        List<AnimeExternalMapping> targets;
        try {
            targets = externalMappingMapper.selectScheduledSyncTargets(
                    ExternalSource.BANGUMI, syncProperties.scheduled().batchSize());
        } catch (RuntimeException ex) {
            releaseLockQuietly(lockToken);
            throw ex;
        }

        if (targets.isEmpty()) {
            releaseLockQuietly(lockToken);
            log.debug("当前无需要定时追更的未完结外部关联番剧");
            return;
        }

        List<Long> animeIds = targets.stream().map(AnimeExternalMapping::getAnimeId).toList();
        AnimeSyncJob job = createPendingJob(
                SyncJobType.SCHEDULED_SYNC, ExternalSource.BANGUMI, SyncTriggerSource.SCHEDULED,
                SyncMode.FILL_MISSING, animeIds.size(), null, lockToken);

        // 复用统一异步工作线程池执行，立即释放 Spring 调度线程不阻塞同池其他定时任务
        submitAsync(job.getId(), lockToken, false,
                () -> executeBatchSync(job.getId(), ExternalSource.BANGUMI, animeIds,
                        SyncMode.FILL_MISSING, true, false, 0L));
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
        try {
            syncJobMapper.insert(job);
            return job;
        } catch (RuntimeException ex) {
            releaseLockQuietly(lockToken);
            throw ex;
        }
    }

    private void submitAsync(Long jobId, String lockToken, boolean throwOnReject, Runnable action) {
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
            if (throwOnReject) {
                throw new BusinessException(ApiCode.SERVICE_UNAVAILABLE, "提交异步同步任务失败，请稍后重试", ex);
            }
            log.error("提交定时同步任务至工作线程池失败: jobId={}, reason={}", jobId, ex.getMessage());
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
            if (i > 0 && !throttleOrDetectInterrupt()) {
                markJobFailedQuietly(jobId, "同步任务执行过程中被中断");
                return;
            }
            if (Thread.currentThread().isInterrupted()) {
                markJobFailedQuietly(jobId, "同步任务执行过程中被中断");
                return;
            }
            String externalId = externalIds.get(i);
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
            if (i > 0 && !throttleOrDetectInterrupt()) {
                markJobFailedQuietly(jobId, "同步任务执行过程中被中断");
                return;
            }
            if (Thread.currentThread().isInterrupted()) {
                markJobFailedQuietly(jobId, "同步任务执行过程中被中断");
                return;
            }
            Long animeId = animeIds.get(i);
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

    private boolean throttleOrDetectInterrupt() {
        Duration interval = syncProperties.requestInterval();
        if (interval == null || !interval.isPositive()) {
            return !Thread.currentThread().isInterrupted();
        }
        try {
            Thread.sleep(interval.toMillis());
            return true;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return false;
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
