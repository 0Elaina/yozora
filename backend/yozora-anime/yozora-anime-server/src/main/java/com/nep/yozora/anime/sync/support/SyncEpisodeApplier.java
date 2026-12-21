package com.nep.yozora.anime.sync.support;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.nep.yozora.anime.api.model.enums.EpisodeType;
import com.nep.yozora.anime.episode.mapper.EpisodeMapper;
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
 * 外部源分集增量合并与映射落库协作者
 * 仅新增缺失分集（默认 DRAFT）与按策略补缺/更新文本字段，严禁变更上下架状态、排序或删除已有分集与视频
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SyncEpisodeApplier {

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

        List<Episode> existingEpisodes = episodeMapper.selectList(new LambdaQueryWrapper<Episode>()
                .eq(Episode::getAnimeId, animeId)
                .isNull(Episode::getDeletedAt));
        List<EpisodeExternalMapping> existingMappings = episodeExternalMappingMapper.selectList(
                new LambdaQueryWrapper<EpisodeExternalMapping>()
                        .eq(EpisodeExternalMapping::getAnimeId, animeId)
                        .eq(EpisodeExternalMapping::getSource, source));

        Map<Long, Episode> episodeById = new HashMap<>(existingEpisodes.size());
        Map<String, Episode> episodeByTypeNumber = new HashMap<>(existingEpisodes.size());
        for (Episode ep : existingEpisodes) {
            episodeById.put(ep.getId(), ep);
            episodeByTypeNumber.put(typeNumberKey(ep.getEpisodeType(), ep.getEpisodeNumber()), ep);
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

        // 批量检查传入外部剧集 ID 是否已被其他番剧占用，避免在 PostgreSQL 事务内触发唯一约束中止事务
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

        int added = 0;
        int updated = 0;
        List<Long> updatedPublishedEpisodeIds = new ArrayList<>();
        OffsetDateTime now = TimeUtils.utcNow();

        for (ExternalEpisodeDetail ext : externalEpisodes) {
            if (ext == null || ext.episodeType() == null || !StringUtils.hasText(ext.episodeNumber())) {
                continue;
            }
            String key = typeNumberKey(ext.episodeType(), ext.episodeNumber());
            Episode existing = episodeByExternalId.get(ext.externalEpisodeId());
            if (existing == null) {
                existing = episodeByTypeNumber.get(key);
            }

            if (existing == null) {
                Episode created = buildDraftEpisode(animeId, ext);
                episodeMapper.insert(created);
                episodeById.put(created.getId(), created);
                episodeByTypeNumber.put(key, created);
                ensureEpisodeMapping(animeId, created.getId(), source, ext.externalEpisodeId(),
                        episodeByExternalId, mappedExternalIdByEpisodeId, occupiedExternalIds, created);
                added++;
                continue;
            }

            ensureEpisodeMapping(animeId, existing.getId(), source, ext.externalEpisodeId(),
                    episodeByExternalId, mappedExternalIdByEpisodeId, occupiedExternalIds, existing);

            if (updateExistingEpisodeIfNeeded(existing, ext, syncMode, now)) {
                updated++;
                if (existing.getPublishStatus() == EpisodePublishStatus.PUBLISHED) {
                    updatedPublishedEpisodeIds.add(existing.getId());
                }
            }
        }

        return new EpisodeSyncOutcome(added, updated, List.copyOf(updatedPublishedEpisodeIds));
    }

    private Episode buildDraftEpisode(Long animeId, ExternalEpisodeDetail ext) {
        Episode episode = new Episode();
        episode.setAnimeId(animeId);
        episode.setEpisodeType(ext.episodeType());
        episode.setEpisodeNumber(ext.episodeNumber().strip());
        episode.setTitle(ext.title());
        episode.setOriginalTitle(ext.originalTitle());
        episode.setSummary(ext.summary());
        episode.setAirDate(ext.airDate());
        episode.setSortOrder(ext.sortOrder());
        episode.setPublishStatus(EpisodePublishStatus.DRAFT);
        return episode;
    }

    private void ensureEpisodeMapping(
            Long animeId,
            Long episodeId,
            ExternalSource source,
            String externalEpisodeId,
            Map<String, Episode> episodeByExternalId,
            Map<Long, String> mappedExternalIdByEpisodeId,
            Set<String> occupiedExternalIds,
            Episode episode) {
        if (!StringUtils.hasText(externalEpisodeId)
                || mappedExternalIdByEpisodeId.containsKey(episodeId)
                || episodeByExternalId.containsKey(externalEpisodeId)
                || occupiedExternalIds.contains(externalEpisodeId)) {
            return;
        }
        EpisodeExternalMapping mapping = new EpisodeExternalMapping();
        mapping.setAnimeId(animeId);
        mapping.setEpisodeId(episodeId);
        mapping.setSource(source);
        mapping.setExternalEpisodeId(externalEpisodeId);
        episodeExternalMappingMapper.insert(mapping);
        episodeByExternalId.put(externalEpisodeId, episode);
        mappedExternalIdByEpisodeId.put(episodeId, externalEpisodeId);
    }

    private boolean updateExistingEpisodeIfNeeded(
            Episode existing,
            ExternalEpisodeDetail ext,
            SyncMode syncMode,
            OffsetDateTime now) {
        String newTitle = mergeText(existing.getTitle(), ext.title(), syncMode, true);
        String newOriginalTitle = mergeText(existing.getOriginalTitle(), ext.originalTitle(), syncMode, false);
        String newSummary = mergeText(existing.getSummary(), ext.summary(), syncMode, false);
        LocalDate newAirDate = mergeDate(existing.getAirDate(), ext.airDate(), syncMode);

        boolean changed = !Objects.equals(existing.getTitle(), newTitle)
                || !Objects.equals(existing.getOriginalTitle(), newOriginalTitle)
                || !Objects.equals(existing.getSummary(), newSummary)
                || !Objects.equals(existing.getAirDate(), newAirDate);
        if (!changed) {
            return false;
        }

        episodeMapper.update(null, new LambdaUpdateWrapper<Episode>()
                .eq(Episode::getId, existing.getId())
                .isNull(Episode::getDeletedAt)
                .set(Episode::getTitle, newTitle)
                .set(Episode::getOriginalTitle, newOriginalTitle)
                .set(Episode::getSummary, newSummary)
                .set(Episode::getAirDate, newAirDate)
                .set(Episode::getUpdatedAt, now));
        existing.setTitle(newTitle);
        existing.setOriginalTitle(newOriginalTitle);
        existing.setSummary(newSummary);
        existing.setAirDate(newAirDate);
        return true;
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

    private String typeNumberKey(EpisodeType type, String number) {
        return type.name() + "#" + number.strip().toLowerCase(Locale.ROOT);
    }

    public record EpisodeSyncOutcome(int added, int updated, List<Long> updatedPublishedEpisodeIds) {
        public static EpisodeSyncOutcome empty() {
            return new EpisodeSyncOutcome(0, 0, List.of());
        }
    }
}
