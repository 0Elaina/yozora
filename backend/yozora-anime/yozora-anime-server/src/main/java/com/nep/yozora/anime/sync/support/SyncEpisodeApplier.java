package com.nep.yozora.anime.sync.support;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.nep.yozora.anime.api.model.enums.EpisodeType;
import com.nep.yozora.anime.episode.mapper.EpisodeMapper;
import com.nep.yozora.anime.episode.mapper.model.EpisodeNumberKey;
import com.nep.yozora.anime.episode.mapper.model.EpisodeSyncMetadataItem;
import com.nep.yozora.anime.episode.model.entity.Episode;
import com.nep.yozora.anime.episode.model.enums.EpisodePublishStatus;
import com.nep.yozora.anime.sync.mapper.EpisodeExternalMappingMapper;
import com.nep.yozora.anime.sync.model.entity.EpisodeExternalMapping;
import com.nep.yozora.anime.sync.model.enums.ExternalSource;
import com.nep.yozora.anime.sync.model.enums.SyncMode;
import com.nep.yozora.anime.sync.provider.model.ExternalEpisodeDetail;
import com.nep.yozora.common.core.utils.TimeUtils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 外部源分集增量合并与批量落库协作者
 * 严格遵循外部 ID 身份绑定（编号回退仅允许匹配未绑定分集，冲突直接跳过保护既有视频），并在内存完成计算后分批持久化
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SyncEpisodeApplier {

    private static final int PERSIST_BATCH_SIZE = 100;

    private final EpisodeMapper episodeMapper;
    private final EpisodeExternalMappingMapper episodeExternalMappingMapper;

    public EpisodeSyncOutcome applyEpisodes(
            Long animeId,
            ExternalSource source,
            List<ExternalEpisodeDetail> externalEpisodes,
            SyncMode syncMode) {
        if (externalEpisodes == null || externalEpisodes.isEmpty()) {
            return EpisodeSyncOutcome.empty();
        }

        // 在事务内按主键有序锁定该番剧下全部有效分集，防并发上下架或视频切换被覆盖
        List<Episode> existingEpisodes = episodeMapper.selectActiveByAnimeIdForUpdate(animeId);
        List<EpisodeExternalMapping> existingMappings = episodeExternalMappingMapper.selectList(
                new LambdaQueryWrapper<EpisodeExternalMapping>()
                        .eq(EpisodeExternalMapping::getAnimeId, animeId)
                        .eq(EpisodeExternalMapping::getSource, source));

        Map<Long, Episode> episodeById = new HashMap<>(existingEpisodes.size());
        Map<EpisodeNumberKey, Episode> episodeByTypeNumber = new HashMap<>(existingEpisodes.size());
        for (Episode ep : existingEpisodes) {
            episodeById.put(ep.getId(), ep);
            episodeByTypeNumber.put(toNumberKey(ep.getEpisodeType(), ep.getEpisodeNumber()), ep);
        }

        Map<String, Episode> episodeByExternalId = new HashMap<>(existingMappings.size());
        Map<Long, String> mappedExternalIdByEpisodeId = new HashMap<>(existingMappings.size());
        for (EpisodeExternalMapping mapping : existingMappings) {
            Episode target = episodeById.get(mapping.getEpisodeId());
            if (target != null) {
                episodeByExternalId.put(mapping.getExternalEpisodeId(), target);
                mappedExternalIdByEpisodeId.put(target.getId(), mapping.getExternalEpisodeId());
            }
        }

        // 批量检查外部剧集 ID 是否已被其他番剧占用，避免事务内唯一约束报错
        List<String> incomingExternalIds = externalEpisodes.stream()
                .map(ExternalEpisodeDetail::externalEpisodeId)
                .filter(StringUtils::hasText)
                .distinct()
                .toList();
        Set<String> occupiedExternalIds = incomingExternalIds.isEmpty()
                ? Set.of()
                : episodeExternalMappingMapper.selectList(new LambdaQueryWrapper<EpisodeExternalMapping>()
                        .select(EpisodeExternalMapping::getExternalEpisodeId)
                        .eq(EpisodeExternalMapping::getSource, source)
                        .in(EpisodeExternalMapping::getExternalEpisodeId, incomingExternalIds))
                        .stream()
                        .map(EpisodeExternalMapping::getExternalEpisodeId)
                        .collect(Collectors.toSet());

        List<Episode> episodesToInsert = new ArrayList<>();
        List<EpisodeExternalMapping> mappingsToInsert = new ArrayList<>();
        Map<Long, EpisodeSyncMetadataItem> updatesByEpisodeId = new LinkedHashMap<>();
        List<Long> updatedPublishedEpisodeIds = new ArrayList<>();
        OffsetDateTime now = TimeUtils.utcNow();

        for (ExternalEpisodeDetail ext : externalEpisodes) {
            if (ext == null || ext.episodeType() == null || !StringUtils.hasText(ext.episodeNumber())) {
                continue;
            }
            EpisodeNumberKey key = toNumberKey(ext.episodeType(), ext.episodeNumber());
            Episode existing = StringUtils.hasText(ext.externalEpisodeId())
                    ? episodeByExternalId.get(ext.externalEpisodeId())
                    : null;

            if (existing == null) {
                Episode byTypeNumber = episodeByTypeNumber.get(key);
                if (byTypeNumber != null) {
                    // 仅允许尚未绑定任何外部分集的本地手工分集参与编号回退匹配；已绑定其他外部分集时视为编号冲突，直接跳过保护既有分集与视频
                    if (mappedExternalIdByEpisodeId.containsKey(byTypeNumber.getId())) {
                        log.warn("跳过分集编号冲突条目，保护已绑定本地分集: animeId={}, incomingExternalId={}, conflictEpisodeId={}, boundExternalId={}, type={}, number={}",
                                animeId, ext.externalEpisodeId(), byTypeNumber.getId(),
                                mappedExternalIdByEpisodeId.get(byTypeNumber.getId()),
                                ext.episodeType(), ext.episodeNumber());
                        continue;
                    }
                    existing = byTypeNumber;
                }
            }

            if (existing == null) {
                Episode created = buildDraftEpisode(animeId, ext, now);
                episodesToInsert.add(created);
                episodeById.put(created.getId(), created);
                episodeByTypeNumber.put(key, created);
                queueMappingIfEligible(animeId, created.getId(), source, ext.externalEpisodeId(),
                        episodeByExternalId, mappedExternalIdByEpisodeId, occupiedExternalIds, created,
                        mappingsToInsert);
                continue;
            }

            queueMappingIfEligible(animeId, existing.getId(), source, ext.externalEpisodeId(),
                    episodeByExternalId, mappedExternalIdByEpisodeId, occupiedExternalIds, existing,
                    mappingsToInsert);

            EpisodeSyncMetadataItem updatedItem = computeMetadataUpdate(existing, ext, syncMode);
            if (updatedItem != null) {
                boolean firstQueued = updatesByEpisodeId.put(existing.getId(), updatedItem) == null;
                if (firstQueued && existing.getPublishStatus() == EpisodePublishStatus.PUBLISHED) {
                    updatedPublishedEpisodeIds.add(existing.getId());
                }
            }
        }

        List<EpisodeSyncMetadataItem> metadataUpdates = new ArrayList<>(updatesByEpisodeId.values());

        // 在事务内分批持久化新增分集、映射及限定字段的元数据更新，绝不碰 publishStatus/activeVideoId/sortOrder
        for (int start = 0; start < episodesToInsert.size(); start += PERSIST_BATCH_SIZE) {
            int end = Math.min(start + PERSIST_BATCH_SIZE, episodesToInsert.size());
            episodeMapper.insert(episodesToInsert.subList(start, end));
        }
        for (int start = 0; start < mappingsToInsert.size(); start += PERSIST_BATCH_SIZE) {
            int end = Math.min(start + PERSIST_BATCH_SIZE, mappingsToInsert.size());
            episodeExternalMappingMapper.insert(mappingsToInsert.subList(start, end));
        }
        for (int start = 0; start < metadataUpdates.size(); start += PERSIST_BATCH_SIZE) {
            int end = Math.min(start + PERSIST_BATCH_SIZE, metadataUpdates.size());
            episodeMapper.batchUpdateSyncedMetadata(animeId, metadataUpdates.subList(start, end), now);
        }

        return new EpisodeSyncOutcome(
                episodesToInsert.size(),
                metadataUpdates.size(),
                List.copyOf(updatedPublishedEpisodeIds));
    }

    private Episode buildDraftEpisode(Long animeId, ExternalEpisodeDetail ext, OffsetDateTime now) {
        Episode episode = new Episode();
        episode.setId(IdWorker.getId());
        episode.setAnimeId(animeId);
        episode.setEpisodeType(ext.episodeType());
        episode.setEpisodeNumber(ext.episodeNumber().strip());
        episode.setTitle(ext.title());
        episode.setOriginalTitle(ext.originalTitle());
        episode.setSummary(ext.summary());
        episode.setAirDate(ext.airDate());
        episode.setSortOrder(ext.sortOrder());
        episode.setPublishStatus(EpisodePublishStatus.DRAFT);
        episode.setCreatedAt(now);
        episode.setUpdatedAt(now);
        return episode;
    }

    private void queueMappingIfEligible(
            Long animeId,
            Long episodeId,
            ExternalSource source,
            String externalEpisodeId,
            Map<String, Episode> episodeByExternalId,
            Map<Long, String> mappedExternalIdByEpisodeId,
            Set<String> occupiedExternalIds,
            Episode episode,
            List<EpisodeExternalMapping> mappingsToInsert) {
        if (!StringUtils.hasText(externalEpisodeId)
                || mappedExternalIdByEpisodeId.containsKey(episodeId)
                || episodeByExternalId.containsKey(externalEpisodeId)
                || occupiedExternalIds.contains(externalEpisodeId)) {
            return;
        }
        EpisodeExternalMapping mapping = new EpisodeExternalMapping();
        mapping.setId(IdWorker.getId());
        mapping.setAnimeId(animeId);
        mapping.setEpisodeId(episodeId);
        mapping.setSource(source);
        mapping.setExternalEpisodeId(externalEpisodeId);
        mappingsToInsert.add(mapping);
        episodeByExternalId.put(externalEpisodeId, episode);
        mappedExternalIdByEpisodeId.put(episodeId, externalEpisodeId);
    }

    private EpisodeSyncMetadataItem computeMetadataUpdate(
            Episode existing,
            ExternalEpisodeDetail ext,
            SyncMode syncMode) {
        EpisodeSyncMetadataItem before = new EpisodeSyncMetadataItem(
                existing.getId(),
                existing.getTitle(),
                existing.getOriginalTitle(),
                existing.getSummary(),
                existing.getAirDate());
        EpisodeSyncMetadataItem after = new EpisodeSyncMetadataItem(
                existing.getId(),
                mergeText(existing.getTitle(), ext.title(), syncMode, true),
                mergeText(existing.getOriginalTitle(), ext.originalTitle(), syncMode, false),
                mergeText(existing.getSummary(), ext.summary(), syncMode, false),
                mergeDate(existing.getAirDate(), ext.airDate(), syncMode));
        if (before.equals(after)) {
            return null;
        }
        existing.setTitle(after.title());
        existing.setOriginalTitle(after.originalTitle());
        existing.setSummary(after.summary());
        existing.setAirDate(after.airDate());
        return after;
    }

    private String mergeText(String current, String incoming, SyncMode syncMode, boolean requireNonBlankIncoming) {
        if (syncMode == SyncMode.OVERWRITE_METADATA) {
            if (requireNonBlankIncoming && !StringUtils.hasText(incoming)) {
                return current;
            }
            return incoming;
        }
        return StringUtils.hasText(current) ? current : incoming;
    }

    private LocalDate mergeDate(LocalDate current, LocalDate incoming, SyncMode syncMode) {
        if (syncMode == SyncMode.OVERWRITE_METADATA) {
            return incoming != null ? incoming : current;
        }
        return current != null ? current : incoming;
    }

    private EpisodeNumberKey toNumberKey(EpisodeType type, String number) {
        return new EpisodeNumberKey(type, number.strip().toLowerCase(Locale.ROOT));
    }

    public record EpisodeSyncOutcome(int added, int updated, List<Long> updatedPublishedEpisodeIds) {
        public static EpisodeSyncOutcome empty() {
            return new EpisodeSyncOutcome(0, 0, List.of());
        }
    }
}
