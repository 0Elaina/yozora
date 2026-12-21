package com.nep.yozora.anime.sync.service.impl;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;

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
import com.nep.yozora.anime.sync.provider.bangumi.BangumiFieldMapper;
import com.nep.yozora.anime.sync.provider.model.ExternalAnimeDetail;
import com.nep.yozora.anime.sync.provider.model.ExternalEpisodeDetail;
import com.nep.yozora.anime.sync.service.AnimeSyncCoreService;
import com.nep.yozora.anime.sync.support.AnimeFieldMerger;
import com.nep.yozora.anime.sync.support.SyncCoverImporter;
import com.nep.yozora.anime.sync.support.SyncEpisodeApplier;
import com.nep.yozora.anime.sync.support.SyncTaxonomyResolver;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.mybatis.handler.PgJsonbTypeHandler;
import com.nep.yozora.common.redis.helper.RedisHelper;
import com.nep.yozora.file.api.helper.FileAssetHelper;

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
    private final FileAssetHelper fileAssetHelper;
    private final RedisHelper redisHelper;
    private final EpisodeCacheHelper episodeCacheHelper;
    private final AnimeEventPublisher animeEventPublisher;
    private final AnimeSyncProperties syncProperties;

    @Override
    public AnimeSyncResultVO importAnime(ImportAnimeRequest request, Long operatorId) {
        ExternalSource source = request.resolvedSource();
        String externalId = request.externalId().strip();

        if (animeExternalMappingMapper.exists(new LambdaQueryWrapper<AnimeExternalMapping>()
                .eq(AnimeExternalMapping::getSource, source)
                .eq(AnimeExternalMapping::getExternalId, externalId))) {
            throw new BusinessException(AnimeApiCode.EXTERNAL_ANIME_ALREADY_IMPORTED);
        }

        // 在事务外完成外部 API 拉取、分类标签解析与封面转存，避免长事务占用数据库连接
        AnimeSourceProvider provider = providerRegistry.getRequired(source);
        ExternalAnimeDetail detail = provider.getSubjectDetail(externalId);
        List<ExternalEpisodeDetail> episodes = request.resolvedSyncEpisodes()
                ? provider.getEpisodes(detail.externalId(), syncProperties.maxEpisodesPerAnime())
                : List.of();
        BroadcastStatus broadcastStatus = BangumiFieldMapper.deriveBroadcastStatus(
                detail.releaseDate(), detail.totalEpisodes(), episodes);

        Long categoryId = taxonomyResolver.resolveCategoryId(request.categoryId(), detail.platform());
        List<Long> tagIds = taxonomyResolver.resolveTagIdsForImport(
                detail.tags(), detail.studio(), detail.platform(), request.resolvedAutoCreateTags());
        SyncCoverImporter.CoverImportResult coverResult = coverImporter.importCoverSafely(
                detail.coverUrl(), operatorId);

        OffsetDateTime now = TimeUtils.utcNow();
        Anime anime = buildDraftAnime(detail, categoryId, broadcastStatus, coverResult);

        SyncEpisodeApplier.EpisodeSyncOutcome episodeOutcome;
        try {
            episodeOutcome = transactionTemplate.execute(status -> {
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
                mapping.setLastSyncStatus(ExternalSyncStatus.SUCCEEDED);
                mapping.setLastSyncedAt(now);
                animeExternalMappingMapper.insert(mapping);

                return request.resolvedSyncEpisodes()
                        ? episodeApplier.applyEpisodes(anime.getId(), source, episodes, SyncMode.FILL_MISSING)
                        : SyncEpisodeApplier.EpisodeSyncOutcome.empty();
            });
        } catch (DuplicateKeyException ex) {
            cleanupClaimedCoverQuietly(coverResult);
            throw new BusinessException(AnimeApiCode.EXTERNAL_ANIME_ALREADY_IMPORTED);
        } catch (RuntimeException ex) {
            cleanupClaimedCoverQuietly(coverResult);
            throw ex;
        }

        SyncEpisodeApplier.EpisodeSyncOutcome safeOutcome = episodeOutcome != null
                ? episodeOutcome
                : SyncEpisodeApplier.EpisodeSyncOutcome.empty();
        log.info("外部番剧导入成功: source={}, externalId={}, animeId={}, episodesAdded={}, coverImported={}",
                source, detail.externalId(), anime.getId(), safeOutcome.added(), coverResult.imported());
        return AnimeSyncResultVO.builder()
                .animeId(String.valueOf(anime.getId()))
                .source(source)
                .externalId(detail.externalId())
                .title(anime.getTitle())
                .created(true)
                .episodesAdded(safeOutcome.added())
                .episodesUpdated(safeOutcome.updated())
                .coverImported(coverResult.imported())
                .warning(coverResult.warning())
                .build();
    }

    @Override
    public AnimeSyncResultVO syncAnime(Long animeId, SyncAnimeRequest request, Long operatorId) {
        ExternalSource source = request.resolvedSource();
        SyncMode syncMode = request.resolvedSyncMode();

        Anime existing = animeMapper.selectOne(new LambdaQueryWrapper<Anime>()
                .eq(Anime::getId, animeId)
                .isNull(Anime::getDeletedAt));
        if (existing == null) {
            throw new BusinessException(AnimeApiCode.ANIME_NOT_FOUND);
        }
        AnimeExternalMapping mapping = animeExternalMappingMapper.selectOne(
                new LambdaQueryWrapper<AnimeExternalMapping>()
                        .eq(AnimeExternalMapping::getAnimeId, animeId)
                        .eq(AnimeExternalMapping::getSource, source));
        if (mapping == null) {
            throw new BusinessException(AnimeApiCode.EXTERNAL_MAPPING_NOT_FOUND);
        }

        AnimeSourceProvider provider = providerRegistry.getRequired(source);
        ExternalAnimeDetail detail;
        List<ExternalEpisodeDetail> episodes;
        try {
            detail = provider.getSubjectDetail(mapping.getExternalId());
            episodes = request.resolvedSyncEpisodes()
                    ? provider.getEpisodes(detail.externalId(), syncProperties.maxEpisodesPerAnime())
                    : List.of();
        } catch (RuntimeException ex) {
            recordMappingFailure(mapping.getId(), ex.getMessage());
            throw ex;
        }

        BroadcastStatus derivedStatus = BangumiFieldMapper.deriveBroadcastStatus(
                detail.releaseDate(), detail.totalEpisodes(), episodes);
        boolean shouldImportCover = existing.getCoverFileId() == null
                || (syncMode == SyncMode.OVERWRITE_METADATA && request.resolvedReplaceCover());
        SyncCoverImporter.CoverImportResult coverResult = shouldImportCover
                ? coverImporter.importCoverSafely(detail.coverUrl(), operatorId)
                : SyncCoverImporter.CoverImportResult.none();

        OffsetDateTime now = TimeUtils.utcNow();
        AnimeFieldMerger.MergedAnimeFields merged = AnimeFieldMerger.merge(
                existing, detail, derivedStatus, coverResult, syncMode);

        SyncEpisodeApplier.EpisodeSyncOutcome episodeOutcome;
        try {
            episodeOutcome = transactionTemplate.execute(status -> {
                if (merged.changed()) {
                    animeMapper.update(null, new LambdaUpdateWrapper<Anime>()
                            .eq(Anime::getId, animeId)
                            .isNull(Anime::getDeletedAt)
                            .set(Anime::getTitle, merged.title())
                            .set(Anime::getOriginalTitle, merged.originalTitle())
                            .set(Anime::getAliases, merged.aliases(), PgJsonbTypeHandler.MAPPING)
                            .set(Anime::getSummary, merged.summary())
                            .set(Anime::getCoverFileId, merged.coverFileId())
                            .set(Anime::getCoverObjectKey, merged.coverObjectKey())
                            .set(Anime::getStudio, merged.studio())
                            .set(Anime::getRegion, merged.region())
                            .set(Anime::getReleaseDate, merged.releaseDate())
                            .set(Anime::getReleaseYear, merged.releaseYear())
                            .set(Anime::getReleaseSeason, merged.releaseSeason())
                            .set(Anime::getBroadcastWeekday, merged.broadcastWeekday())
                            .set(Anime::getTotalEpisodes, merged.totalEpisodes())
                            .set(Anime::getBroadcastStatus, merged.broadcastStatus())
                            .set(Anime::getUpdatedAt, now));
                }

                SyncEpisodeApplier.EpisodeSyncOutcome epResult = request.resolvedSyncEpisodes()
                        ? episodeApplier.applyEpisodes(animeId, source, episodes, syncMode)
                        : SyncEpisodeApplier.EpisodeSyncOutcome.empty();

                animeExternalMappingMapper.update(null, new LambdaUpdateWrapper<AnimeExternalMapping>()
                        .eq(AnimeExternalMapping::getId, mapping.getId())
                        .set(AnimeExternalMapping::getExternalUrl, detail.externalUrl())
                        .set(AnimeExternalMapping::getLastSyncStatus, ExternalSyncStatus.SUCCEEDED)
                        .set(AnimeExternalMapping::getLastSyncError, null)
                        .set(AnimeExternalMapping::getLastSyncedAt, now)
                        .set(AnimeExternalMapping::getUpdatedAt, now));
                return epResult;
            });
        } catch (RuntimeException ex) {
            cleanupClaimedCoverQuietly(coverResult);
            recordMappingFailure(mapping.getId(), ex.getMessage());
            throw ex;
        }

        SyncEpisodeApplier.EpisodeSyncOutcome safeOutcome = episodeOutcome != null
                ? episodeOutcome
                : SyncEpisodeApplier.EpisodeSyncOutcome.empty();

        // 若替换了旧封面且旧文件不再被其他有效番剧引用，静默触发逻辑删除回收空间
        if (coverResult.imported()
                && existing.getCoverFileId() != null
                && !Objects.equals(existing.getCoverFileId(), merged.coverFileId())
                && !Objects.equals(existing.getCoverFileId(), existing.getBannerFileId())) {
            deleteCoverIfUnreferencedQuietly(existing.getCoverFileId());
        }

        // 已上架番剧同步后刷新公开缓存并广播搜索索引增量更新事件
        if (existing.getPublishStatus() == PublishStatus.PUBLISHED) {
            if (merged.changed()) {
                try {
                    redisHelper.delete(CatalogRedisConstants.publicKeys(animeId));
                } finally {
                    animeEventPublisher.publishAnimeChangedQuietly(List.of(animeId));
                }
            }
            if (!safeOutcome.updatedPublishedEpisodeIds().isEmpty()) {
                episodeCacheHelper.evictByAnime(animeId, safeOutcome.updatedPublishedEpisodeIds(), false);
            }
        }

        log.info("番剧外部增量同步完成: animeId={}, source={}, mode={}, metadataChanged={}, epAdded={}, epUpdated={}",
                animeId, source, syncMode, merged.changed(), safeOutcome.added(), safeOutcome.updated());
        return AnimeSyncResultVO.builder()
                .animeId(String.valueOf(animeId))
                .source(source)
                .externalId(detail.externalId())
                .title(merged.title())
                .created(false)
                .episodesAdded(safeOutcome.added())
                .episodesUpdated(safeOutcome.updated())
                .coverImported(coverResult.imported())
                .warning(coverResult.warning())
                .build();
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

    private void recordMappingFailure(Long mappingId, String reason) {
        String truncated = StringUtils.hasText(reason)
                ? (reason.length() <= 500 ? reason : reason.substring(0, 500))
                : "外部同步失败";
        OffsetDateTime now = TimeUtils.utcNow();
        try {
            animeExternalMappingMapper.update(null, new LambdaUpdateWrapper<AnimeExternalMapping>()
                    .eq(AnimeExternalMapping::getId, mappingId)
                    .set(AnimeExternalMapping::getLastSyncStatus, ExternalSyncStatus.FAILED)
                    .set(AnimeExternalMapping::getLastSyncError, truncated)
                    .set(AnimeExternalMapping::getLastSyncedAt, now)
                    .set(AnimeExternalMapping::getUpdatedAt, now));
        } catch (RuntimeException ex) {
            log.warn("回写外部映射失败状态异常: mappingId={}, reason={}", mappingId, ex.getMessage());
        }
    }

    private void cleanupClaimedCoverQuietly(SyncCoverImporter.CoverImportResult coverResult) {
        if (coverResult != null && coverResult.imported() && coverResult.fileId() != null) {
            fileAssetHelper.deleteQuietly(coverResult.fileId());
        }
    }

    private void deleteCoverIfUnreferencedQuietly(Long fileId) {
        boolean stillReferenced = animeMapper.exists(new LambdaQueryWrapper<Anime>()
                .isNull(Anime::getDeletedAt)
                .and(w -> w.eq(Anime::getCoverFileId, fileId).or().eq(Anime::getBannerFileId, fileId)));
        if (!stillReferenced) {
            fileAssetHelper.deleteQuietly(fileId);
        }
    }
}
