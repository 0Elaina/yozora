package com.nep.yozora.anime.sync.service.impl;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.nep.yozora.anime.api.constants.AnimeApiCode;
import com.nep.yozora.anime.api.model.enums.BroadcastStatus;
import com.nep.yozora.anime.catalog.constants.CatalogRedisConstants;
import com.nep.yozora.anime.catalog.mapper.AnimeMapper;
import com.nep.yozora.anime.catalog.mapper.AnimeTagMapper;
import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.anime.catalog.model.entity.AnimeTag;
import com.nep.yozora.anime.catalog.model.enums.PublishStatus;
import com.nep.yozora.anime.common.config.properties.AnimeSyncProperties;
import com.nep.yozora.anime.common.mq.AnimeEventPublisher;
import com.nep.yozora.anime.episode.support.EpisodeCacheHelper;
import com.nep.yozora.anime.sync.constants.SyncRedisConstants;
import com.nep.yozora.anime.sync.mapper.AnimeExternalMappingMapper;
import com.nep.yozora.anime.sync.model.dto.ImportAnimeRequest;
import com.nep.yozora.anime.sync.model.dto.SyncAnimeRequest;
import com.nep.yozora.anime.sync.model.entity.AnimeExternalMapping;
import com.nep.yozora.anime.sync.model.enums.ExternalSource;
import com.nep.yozora.anime.sync.model.enums.ExternalSyncStatus;
import com.nep.yozora.anime.sync.model.enums.SyncMode;
import com.nep.yozora.anime.sync.model.vo.AnimeSyncResultVO;
import com.nep.yozora.anime.sync.provider.AnimeSourceProvider;
import com.nep.yozora.anime.sync.provider.AnimeSourceProviderRegistry;
import com.nep.yozora.anime.sync.provider.model.ExternalAnimeDetail;
import com.nep.yozora.anime.sync.provider.model.ExternalEpisodePage;
import com.nep.yozora.anime.sync.service.AnimeSyncCoreService;
import com.nep.yozora.anime.sync.support.AnimeFieldMerger;
import com.nep.yozora.anime.sync.support.SyncApplyResult;
import com.nep.yozora.anime.sync.support.SyncCoverImporter;
import com.nep.yozora.anime.sync.support.SyncEpisodeApplier;
import com.nep.yozora.anime.sync.support.SyncTaxonomyResolver;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.mybatis.handler.PgJsonbTypeHandler;
import com.nep.yozora.common.redis.helper.DistributedLockHelper;
import com.nep.yozora.common.redis.helper.RedisHelper;
import com.nep.yozora.file.api.helper.FileCleanupOutboxHelper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class AnimeSyncCoreServiceImpl implements AnimeSyncCoreService {

    private final AnimeSourceProviderRegistry providerRegistry;
    private final AnimeExternalMappingMapper animeExternalMappingMapper;
    private final AnimeMapper animeMapper;
    private final AnimeTagMapper animeTagMapper;
    private final SyncTaxonomyResolver taxonomyResolver;
    private final SyncCoverImporter coverImporter;
    private final SyncEpisodeApplier episodeApplier;
    private final TransactionTemplate transactionTemplate;
    private final FileCleanupOutboxHelper fileCleanupOutboxHelper;
    private final RedisHelper redisHelper;
    private final RedissonClient redissonClient;
    private final EpisodeCacheHelper episodeCacheHelper;
    private final AnimeEventPublisher animeEventPublisher;
    private final AnimeSyncProperties syncProperties;

    @Override
    public AnimeSyncResultVO importAnime(ImportAnimeRequest request, Long operatorId) {
        ExternalSource source = request.resolvedSource();
        AnimeSourceProvider provider = providerRegistry.getRequired(source);
        String externalId = provider.normalizeExternalId(request.externalId());

        if (animeExternalMappingMapper.exists(new LambdaQueryWrapper<AnimeExternalMapping>()
                .eq(AnimeExternalMapping::getSource, source)
                .eq(AnimeExternalMapping::getExternalId, externalId))) {
            throw new BusinessException(AnimeApiCode.EXTERNAL_ANIME_ALREADY_IMPORTED);
        }

        // 在事务外完成外部 API 拉取、分类标签解析与封面转存，避免长事务占用数据库连接
        ExternalAnimeDetail detail = provider.getSubjectDetail(externalId);
        ExternalEpisodePage episodePage = request.resolvedSyncEpisodes()
                ? provider.getEpisodes(detail.externalId(), syncProperties.maxEpisodesPerAnime())
                : null;
        BroadcastStatus broadcastStatus = provider.resolveBroadcastStatus(detail, episodePage, null);

        Long categoryId = taxonomyResolver.resolveCategoryId(request.categoryId(), detail.platform());
        List<Long> tagIds = taxonomyResolver.resolveTagIdsForImport(
                detail.tags(), detail.studio(), detail.platform(), request.resolvedAutoCreateTags());
        SyncCoverImporter.CoverImportResult coverResult = coverImporter.importCoverSafely(
                detail.coverUrl(), operatorId);

        String incompleteEpisodesWarning = buildIncompleteEpisodesWarning(episodePage);
        OffsetDateTime now = TimeUtils.utcNow();
        Anime anime = buildDraftAnime(detail, categoryId, broadcastStatus, coverResult);

        List<Long> claimedCoverIds = extractClaimedCoverIds(coverResult);
        SyncEpisodeApplier.EpisodeSyncOutcome episodeOutcome;
        try {
            episodeOutcome = fileCleanupOutboxHelper.executeWithRollbackCompensation(
                    transactionTemplate,
                    claimedCoverIds,
                    "importAnime:source=" + source + ",externalId=" + detail.externalId(),
                    () -> {
                        animeMapper.insert(anime);
                        if (!tagIds.isEmpty()) {
                            List<AnimeTag> animeTags = tagIds.stream().map(tagId -> {
                                AnimeTag at = new AnimeTag();
                                at.setAnimeId(anime.getId());
                                at.setTagId(tagId);
                                return at;
                            }).toList();
                            animeTagMapper.insert(animeTags);
                        }

                        AnimeExternalMapping mapping = new AnimeExternalMapping();
                        mapping.setAnimeId(anime.getId());
                        mapping.setSource(source);
                        mapping.setExternalId(detail.externalId());
                        mapping.setExternalUrl(detail.externalUrl());
                        mapping.setAutoSyncEnabled(request.resolvedAutoSyncEnabled());
                        mapping.setLastSyncStatus(incompleteEpisodesWarning == null
                                ? ExternalSyncStatus.SUCCEEDED
                                : ExternalSyncStatus.FAILED);
                        mapping.setLastSyncError(incompleteEpisodesWarning);
                        mapping.setLastSyncedAt(now);
                        animeExternalMappingMapper.insert(mapping);

                        return episodePage != null
                                ? episodeApplier.applyEpisodes(
                                        anime.getId(), source, episodePage.episodes(), SyncMode.FILL_MISSING)
                                : SyncEpisodeApplier.EpisodeSyncOutcome.empty();
                    });
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(AnimeApiCode.EXTERNAL_ANIME_ALREADY_IMPORTED);
        }

        SyncEpisodeApplier.EpisodeSyncOutcome safeOutcome = episodeOutcome != null
                ? episodeOutcome
                : SyncEpisodeApplier.EpisodeSyncOutcome.empty();
        log.info("外部番剧导入完成: source={}, externalId={}, animeId={}, episodesAdded={}, coverImported={}, incompleteEpisodes={}",
                source, detail.externalId(), anime.getId(), safeOutcome.added(), coverResult.imported(),
                incompleteEpisodesWarning != null);
        return AnimeSyncResultVO.builder()
                .animeId(String.valueOf(anime.getId()))
                .source(source)
                .externalId(detail.externalId())
                .title(anime.getTitle())
                .created(true)
                .episodesAdded(safeOutcome.added())
                .episodesUpdated(safeOutcome.updated())
                .coverImported(coverResult.imported())
                .warning(joinWarnings(coverResult.warning(), incompleteEpisodesWarning))
                .build();
    }

    @Override
    public AnimeSyncResultVO syncAnime(Long animeId, SyncAnimeRequest request, Long operatorId) {
        // 按番剧粒度加分布式互斥锁，串行化手动同步与定时追更，避免远端旧快照后发覆盖新数据
        String lockKey = SyncRedisConstants.animeSyncLockKey(animeId);
        RLock syncLock = redissonClient.getLock(lockKey);
        boolean locked;
        try {
            locked = syncLock.tryLock(0, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new BusinessException(ApiCode.CONFLICT, "番剧同步等待锁被中断，请稍后重试");
        }
        if (!locked) {
            throw new BusinessException(ApiCode.CONFLICT, "该番剧正在同步中，请稍后重试");
        }
        try {
            return executeSyncAnime(animeId, request, operatorId);
        } finally {
            DistributedLockHelper.unlockQuietly(syncLock, lockKey);
        }
    }

    private AnimeSyncResultVO executeSyncAnime(Long animeId, SyncAnimeRequest request, Long operatorId) {
        ExternalSource source = request.resolvedSource();
        SyncMode syncMode = request.resolvedSyncMode();

        Anime precheckAnime = animeMapper.selectOne(new LambdaQueryWrapper<Anime>()
                .eq(Anime::getId, animeId)
                .isNull(Anime::getDeletedAt));
        if (precheckAnime == null) {
            throw new BusinessException(AnimeApiCode.ANIME_NOT_FOUND);
        }
        AnimeExternalMapping precheckMapping = animeExternalMappingMapper.selectOne(
                new LambdaQueryWrapper<AnimeExternalMapping>()
                        .eq(AnimeExternalMapping::getAnimeId, animeId)
                        .eq(AnimeExternalMapping::getSource, source));
        if (precheckMapping == null) {
            throw new BusinessException(AnimeApiCode.EXTERNAL_MAPPING_NOT_FOUND);
        }

        String expectedExternalId = precheckMapping.getExternalId();

        // 事务外执行远端元数据、完整分页分集与封面拉取，避免占用数据库连接
        AnimeSourceProvider provider = providerRegistry.getRequired(source);
        ExternalAnimeDetail detail;
        ExternalEpisodePage episodePage;
        try {
            detail = provider.getSubjectDetail(expectedExternalId);
            episodePage = request.resolvedSyncEpisodes()
                    ? provider.getEpisodes(detail.externalId(), syncProperties.maxEpisodesPerAnime())
                    : null;
        } catch (RuntimeException ex) {
            recordMappingFailure(precheckMapping.getId(), expectedExternalId, ex.getMessage());
            throw ex;
        }

        boolean shouldPrefetchCover = precheckAnime.getCoverFileId() == null
                || (syncMode == SyncMode.OVERWRITE_METADATA && request.resolvedReplaceCover());
        SyncCoverImporter.CoverImportResult fetchedCover = shouldPrefetchCover
                ? coverImporter.importCoverSafely(detail.coverUrl(), operatorId)
                : SyncCoverImporter.CoverImportResult.none();

        String incompleteEpisodesWarning = buildIncompleteEpisodesWarning(episodePage);

        // 在写入事务内行锁重读最新番剧与映射，防并发人工编辑、解绑换绑或删番被旧快照覆盖；仅在明确回滚时补偿新封面
        List<Long> claimedCoverIds = extractClaimedCoverIds(fetchedCover);
        SyncApplyResult applyResult;
        try {
            applyResult = fileCleanupOutboxHelper.executeWithRollbackCompensation(
                    transactionTemplate,
                    claimedCoverIds,
                    "syncAnime:animeId=" + animeId + ",source=" + source,
                    () -> {
                        Anime lockedAnime = animeMapper.selectOne(new LambdaQueryWrapper<Anime>()
                                .eq(Anime::getId, animeId)
                                .isNull(Anime::getDeletedAt)
                                .last("FOR UPDATE"));
                        if (lockedAnime == null) {
                            throw new BusinessException(AnimeApiCode.ANIME_NOT_FOUND);
                        }

                        AnimeExternalMapping lockedMapping = animeExternalMappingMapper.selectByIdForUpdate(
                                precheckMapping.getId());
                        if (lockedMapping == null
                                || !Objects.equals(lockedMapping.getAnimeId(), animeId)
                                || lockedMapping.getSource() != source
                                || !Objects.equals(lockedMapping.getExternalId(), expectedExternalId)) {
                            throw new BusinessException(AnimeApiCode.EXTERNAL_MAPPING_NOT_FOUND,
                                    "同步期间外部源映射已变更或解除，本次同步已取消");
                        }

                        boolean canApplyCover = fetchedCover.imported()
                                && (lockedAnime.getCoverFileId() == null
                                        || (syncMode == SyncMode.OVERWRITE_METADATA && request.resolvedReplaceCover()));
                        SyncCoverImporter.CoverImportResult effectiveCover = canApplyCover
                                ? fetchedCover
                                : SyncCoverImporter.CoverImportResult.none();

                        BroadcastStatus derivedStatus = provider.resolveBroadcastStatus(
                                detail, episodePage, lockedAnime.getBroadcastStatus());
                        AnimeFieldMerger.MergedAnimeFields merged = AnimeFieldMerger.merge(
                                lockedAnime, detail, derivedStatus, effectiveCover, syncMode);
                        AnimeFieldMerger.AnimeSyncSnapshot fields = merged.fields();

                        OffsetDateTime now = TimeUtils.utcNow();
                        if (merged.changed()) {
                            animeMapper.update(null, new LambdaUpdateWrapper<Anime>()
                                    .eq(Anime::getId, animeId)
                                    .isNull(Anime::getDeletedAt)
                                    .set(Anime::getTitle, fields.title())
                                    .set(Anime::getOriginalTitle, fields.originalTitle())
                                    .set(Anime::getAliases, fields.aliases(), PgJsonbTypeHandler.MAPPING)
                                    .set(Anime::getSummary, fields.summary())
                                    .set(Anime::getCoverFileId, fields.coverFileId())
                                    .set(Anime::getCoverObjectKey, fields.coverObjectKey())
                                    .set(Anime::getStudio, fields.studio())
                                    .set(Anime::getRegion, fields.region())
                                    .set(Anime::getReleaseDate, fields.releaseDate())
                                    .set(Anime::getReleaseYear, fields.releaseYear())
                                    .set(Anime::getReleaseSeason, fields.releaseSeason())
                                    .set(Anime::getBroadcastWeekday, fields.broadcastWeekday())
                                    .set(Anime::getTotalEpisodes, fields.totalEpisodes())
                                    .set(Anime::getBroadcastStatus, fields.broadcastStatus())
                                    .set(Anime::getUpdatedAt, now));
                        }

                        SyncEpisodeApplier.EpisodeSyncOutcome epResult = episodePage != null
                                ? episodeApplier.applyEpisodes(animeId, source, episodePage.episodes(), syncMode)
                                : SyncEpisodeApplier.EpisodeSyncOutcome.empty();

                        animeExternalMappingMapper.update(null, new LambdaUpdateWrapper<AnimeExternalMapping>()
                                .eq(AnimeExternalMapping::getId, lockedMapping.getId())
                                .set(AnimeExternalMapping::getExternalUrl, detail.externalUrl())
                                .set(AnimeExternalMapping::getLastSyncStatus, incompleteEpisodesWarning == null
                                        ? ExternalSyncStatus.SUCCEEDED
                                        : ExternalSyncStatus.FAILED)
                                .set(AnimeExternalMapping::getLastSyncError, incompleteEpisodesWarning)
                                .set(AnimeExternalMapping::getLastSyncedAt, now)
                                .set(AnimeExternalMapping::getUpdatedAt, now));

                        boolean published = lockedAnime.getPublishStatus() == PublishStatus.PUBLISHED;
                        if (published && merged.changed()) {
                            animeEventPublisher.publishAnimeChanged(List.of(animeId));
                        }

                        // 替换旧封面或并发期间已有手动封面导致预拉封面未采用时，同事务写入清理 Outbox
                        if (canApplyCover
                                && lockedAnime.getCoverFileId() != null
                                && !Objects.equals(lockedAnime.getCoverFileId(), fields.coverFileId())
                                && !Objects.equals(lockedAnime.getCoverFileId(), lockedAnime.getBannerFileId())) {
                            fileCleanupOutboxHelper.publishFileIdInTransaction(lockedAnime.getCoverFileId());
                        } else if (fetchedCover.imported() && !canApplyCover) {
                            fileCleanupOutboxHelper.publishFileIdInTransaction(fetchedCover.fileId());
                        }

                        return new SyncApplyResult(
                                fields.title(),
                                merged.changed(),
                                published,
                                canApplyCover,
                                epResult);
                    });
        } catch (RuntimeException ex) {
            recordMappingFailure(precheckMapping.getId(), expectedExternalId, ex.getMessage());
            throw ex;
        }

        SyncEpisodeApplier.EpisodeSyncOutcome safeOutcome = applyResult.episodeOutcome() != null
                ? applyResult.episodeOutcome()
                : SyncEpisodeApplier.EpisodeSyncOutcome.empty();

        if (applyResult.published()) {
            if (applyResult.metadataChanged()) {
                redisHelper.delete(CatalogRedisConstants.publicKeys(animeId));
            }
            if (!safeOutcome.updatedPublishedEpisodeIds().isEmpty()) {
                episodeCacheHelper.evictByAnime(animeId, safeOutcome.updatedPublishedEpisodeIds(), false);
            }
        }

        log.info("番剧外部增量同步完成: animeId={}, source={}, mode={}, metadataChanged={}, epAdded={}, epUpdated={}, incompleteEpisodes={}",
                animeId, source, syncMode, applyResult.metadataChanged(), safeOutcome.added(), safeOutcome.updated(),
                incompleteEpisodesWarning != null);
        return AnimeSyncResultVO.builder()
                .animeId(String.valueOf(animeId))
                .source(source)
                .externalId(detail.externalId())
                .title(applyResult.title())
                .created(false)
                .episodesAdded(safeOutcome.added())
                .episodesUpdated(safeOutcome.updated())
                .coverImported(applyResult.coverApplied())
                .warning(joinWarnings(fetchedCover.warning(), incompleteEpisodesWarning))
                .build();
    }

    private String buildIncompleteEpisodesWarning(ExternalEpisodePage episodePage) {
        if (episodePage == null || episodePage.complete()) {
            return null;
        }
        return "外部源分集数量超过单番同步上限(" + syncProperties.maxEpisodesPerAnime() + ")，仅同步部分分集，请调高配置后重试";
    }

    private String joinWarnings(String first, String second) {
        if (!StringUtils.hasText(first)) {
            return second;
        }
        if (!StringUtils.hasText(second)) {
            return first;
        }
        return first + "；" + second;
    }

    private Anime buildDraftAnime(
            ExternalAnimeDetail detail,
            Long categoryId,
            BroadcastStatus broadcastStatus,
            SyncCoverImporter.CoverImportResult coverResult) {
        Anime anime = new Anime();
        anime.setTitle(detail.title());
        anime.setOriginalTitle(detail.originalTitle());
        anime.setAliases(detail.aliases() != null ? detail.aliases() : List.of());
        anime.setSummary(detail.summary());
        anime.setCategoryId(categoryId);
        anime.setCoverFileId(coverResult.fileId());
        anime.setCoverObjectKey(coverResult.objectKey());
        anime.setStudio(detail.studio());
        anime.setRegion(detail.region());
        anime.setReleaseDate(detail.releaseDate());
        anime.setReleaseYear(detail.releaseYear());
        anime.setReleaseSeason(detail.releaseSeason());
        anime.setBroadcastWeekday(detail.broadcastWeekday());
        anime.setTotalEpisodes(detail.totalEpisodes());
        anime.setBroadcastStatus(broadcastStatus);
        anime.setPublishStatus(PublishStatus.DRAFT);
        return anime;
    }

    private void recordMappingFailure(Long mappingId, String expectedExternalId, String reason) {
        String truncated = StringUtils.hasText(reason)
                ? (reason.length() <= 500 ? reason : reason.substring(0, 500))
                : "外部同步失败";
        OffsetDateTime now = TimeUtils.utcNow();
        try {
            animeExternalMappingMapper.update(null, new LambdaUpdateWrapper<AnimeExternalMapping>()
                    .eq(AnimeExternalMapping::getId, mappingId)
                    .eq(AnimeExternalMapping::getExternalId, expectedExternalId)
                    .set(AnimeExternalMapping::getLastSyncStatus, ExternalSyncStatus.FAILED)
                    .set(AnimeExternalMapping::getLastSyncError, truncated)
                    .set(AnimeExternalMapping::getLastSyncedAt, now)
                    .set(AnimeExternalMapping::getUpdatedAt, now));
        } catch (RuntimeException ex) {
            log.warn("回写外部映射失败状态异常: mappingId={}, reason={}", mappingId, ex.getMessage());
        }
    }

    private List<Long> extractClaimedCoverIds(SyncCoverImporter.CoverImportResult coverResult) {
        if (coverResult != null && coverResult.imported() && coverResult.fileId() != null) {
            return List.of(coverResult.fileId());
        }
        return List.of();
    }
}
