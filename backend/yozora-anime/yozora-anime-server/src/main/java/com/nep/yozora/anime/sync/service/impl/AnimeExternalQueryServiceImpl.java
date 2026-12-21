package com.nep.yozora.anime.sync.service.impl;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.nep.yozora.anime.api.constants.AnimeApiCode;
import com.nep.yozora.anime.api.model.enums.BroadcastStatus;
import com.nep.yozora.anime.catalog.mapper.AnimeMapper;
import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.anime.common.config.properties.AnimeSyncProperties;
import com.nep.yozora.anime.sync.mapper.AnimeExternalMappingMapper;
import com.nep.yozora.anime.sync.mapper.EpisodeExternalMappingMapper;
import com.nep.yozora.anime.sync.model.dto.ExternalSearchQuery;
import com.nep.yozora.anime.sync.model.dto.SaveExternalMappingRequest;
import com.nep.yozora.anime.sync.model.entity.AnimeExternalMapping;
import com.nep.yozora.anime.sync.model.entity.EpisodeExternalMapping;
import com.nep.yozora.anime.sync.model.enums.ExternalSource;
import com.nep.yozora.anime.sync.model.vo.AnimeExternalMappingVO;
import com.nep.yozora.anime.sync.model.vo.ExternalAnimeCandidateVO;
import com.nep.yozora.anime.sync.model.vo.ExternalAnimePreviewVO;
import com.nep.yozora.anime.sync.model.vo.ExternalCalendarDayVO;
import com.nep.yozora.anime.sync.model.vo.ExternalEpisodePreviewVO;
import com.nep.yozora.anime.sync.provider.AnimeSourceProvider;
import com.nep.yozora.anime.sync.provider.AnimeSourceProviderRegistry;
import com.nep.yozora.anime.sync.provider.model.ExternalAnimeDetail;
import com.nep.yozora.anime.sync.provider.model.ExternalAnimeSummary;
import com.nep.yozora.anime.sync.provider.model.ExternalCalendarDay;
import com.nep.yozora.anime.sync.provider.model.ExternalEpisodePage;
import com.nep.yozora.anime.sync.provider.model.ExternalSearchResult;
import com.nep.yozora.anime.sync.provider.model.ExternalTagItem;
import com.nep.yozora.anime.sync.service.AnimeExternalQueryService;
import com.nep.yozora.anime.sync.support.SyncTaxonomyResolver;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.common.core.utils.TimeUtils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class AnimeExternalQueryServiceImpl implements AnimeExternalQueryService {

    private final AnimeSourceProviderRegistry providerRegistry;
    private final AnimeExternalMappingMapper animeExternalMappingMapper;
    private final EpisodeExternalMappingMapper episodeExternalMappingMapper;
    private final AnimeMapper animeMapper;
    private final SyncTaxonomyResolver taxonomyResolver;
    private final AnimeSyncProperties syncProperties;
    private final TransactionTemplate transactionTemplate;

    @Override
    public PageResult<ExternalAnimeCandidateVO> searchExternal(ExternalSearchQuery query) {
        ExternalSource source = query.resolvedSource();
        int page = (int) Math.min(query.resolvedPage(), 100L);
        int size = (int) Math.min(query.resolvedSize(), 25L);

        AnimeSourceProvider provider = providerRegistry.getRequired(source);
        ExternalSearchResult result = provider.search(query.getKeyword(), page, size);
        List<String> externalIds = result.items().stream().map(ExternalAnimeSummary::externalId).toList();
        Map<String, Long> importedMap = findImportedAnimeIds(source, externalIds);

        List<ExternalAnimeCandidateVO> items = result.items().stream()
                .map(summary -> ExternalAnimeCandidateVO.of(summary, importedMap.get(summary.externalId())))
                .toList();
        return new PageResult<>(items, result.total(), page, size);
    }

    @Override
    public List<ExternalCalendarDayVO> getExternalCalendar(ExternalSource source) {
        ExternalSource resolved = source != null ? source : ExternalSource.BANGUMI;
        AnimeSourceProvider provider = providerRegistry.getRequired(resolved);
        List<ExternalCalendarDay> days = provider.getCalendar();

        List<String> allExternalIds = days.stream()
                .flatMap(day -> day.items().stream())
                .map(ExternalAnimeSummary::externalId)
                .distinct()
                .toList();
        Map<String, Long> importedMap = findImportedAnimeIds(resolved, allExternalIds);

        return days.stream()
                .map(day -> new ExternalCalendarDayVO(
                        day.weekday(),
                        day.items().stream()
                                .map(item -> ExternalAnimeCandidateVO.of(item, importedMap.get(item.externalId())))
                                .toList()))
                .toList();
    }

    @Override
    public ExternalAnimePreviewVO previewExternal(ExternalSource source, String externalId) {
        ExternalSource resolved = source != null ? source : ExternalSource.BANGUMI;
        AnimeSourceProvider provider = providerRegistry.getRequired(resolved);
        String normalizedExternalId = provider.normalizeExternalId(externalId);
        ExternalAnimeDetail detail = provider.getSubjectDetail(normalizedExternalId);
        ExternalEpisodePage episodePage = provider.getEpisodes(
                detail.externalId(), 0, syncProperties.maxEpisodesPerAnime());
        BroadcastStatus status = provider.resolveBroadcastStatus(detail, episodePage, null);

        Long localAnimeId = findImportedAnimeIds(resolved, List.of(detail.externalId())).get(detail.externalId());
        List<String> matchedLocalTags = taxonomyResolver.findMatchedLocalTagNames(detail.tags());
        List<String> externalTags = detail.tags() == null
                ? List.of()
                : detail.tags().stream().map(ExternalTagItem::name).toList();

        return ExternalAnimePreviewVO.builder()
                .source(resolved)
                .externalId(detail.externalId())
                .externalUrl(detail.externalUrl())
                .title(detail.title())
                .originalTitle(detail.originalTitle())
                .aliases(detail.aliases())
                .summary(detail.summary())
                .coverUrl(detail.coverUrl())
                .platform(detail.platform())
                .suggestedCategoryCode(syncProperties.resolveCategoryCode(detail.platform()))
                .studio(detail.studio())
                .region(detail.region())
                .releaseDate(detail.releaseDate())
                .releaseYear(detail.releaseYear())
                .releaseSeason(detail.releaseSeason())
                .broadcastWeekday(detail.broadcastWeekday())
                .totalEpisodes(detail.totalEpisodes())
                .broadcastStatus(status)
                .externalTags(externalTags)
                .matchedLocalTags(matchedLocalTags)
                .imported(localAnimeId != null)
                .localAnimeId(localAnimeId != null ? String.valueOf(localAnimeId) : null)
                .episodeCount(episodePage.episodes().size())
                .episodes(episodePage.episodes().stream().map(ExternalEpisodePreviewVO::of).toList())
                .build();
    }

    @Override
    public AnimeExternalMappingVO getMapping(Long animeId, ExternalSource source) {
        requireActiveAnimeExists(animeId);
        ExternalSource resolved = source != null ? source : ExternalSource.BANGUMI;
        AnimeExternalMapping mapping = animeExternalMappingMapper.selectOne(
                new LambdaQueryWrapper<AnimeExternalMapping>()
                        .eq(AnimeExternalMapping::getAnimeId, animeId)
                        .eq(AnimeExternalMapping::getSource, resolved));
        if (mapping == null) {
            throw new BusinessException(AnimeApiCode.EXTERNAL_MAPPING_NOT_FOUND);
        }
        return AnimeExternalMappingVO.of(mapping);
    }

    @Override
    public AnimeExternalMappingVO saveMapping(Long animeId, SaveExternalMappingRequest request) {
        ExternalSource source = request.resolvedSource();
        AnimeSourceProvider provider = providerRegistry.getRequired(source);
        String externalId = provider.normalizeExternalId(request.externalId());
        String externalUrl = StringUtils.hasText(request.externalUrl())
                ? request.externalUrl().strip()
                : defaultExternalUrl(source, externalId);
        boolean autoSyncEnabled = request.resolvedAutoSyncEnabled();

        try {
            AnimeExternalMapping saved = transactionTemplate.execute(status -> {
                requireActiveAnimeExists(animeId);
                // 校验该规范化外部条目未被其他番剧绑定
                AnimeExternalMapping occupied = animeExternalMappingMapper.selectOne(
                        new LambdaQueryWrapper<AnimeExternalMapping>()
                                .eq(AnimeExternalMapping::getSource, source)
                                .eq(AnimeExternalMapping::getExternalId, externalId));
                if (occupied != null && !Objects.equals(occupied.getAnimeId(), animeId)) {
                    throw new BusinessException(AnimeApiCode.EXTERNAL_ANIME_ALREADY_IMPORTED);
                }

                AnimeExternalMapping existing = animeExternalMappingMapper.selectOne(
                        new LambdaQueryWrapper<AnimeExternalMapping>()
                                .eq(AnimeExternalMapping::getAnimeId, animeId)
                                .eq(AnimeExternalMapping::getSource, source));
                if (existing == null) {
                    AnimeExternalMapping created = new AnimeExternalMapping();
                    created.setAnimeId(animeId);
                    created.setSource(source);
                    created.setExternalId(externalId);
                    created.setExternalUrl(externalUrl);
                    created.setAutoSyncEnabled(autoSyncEnabled);
                    created.setEpisodeSyncOffset(0);
                    animeExternalMappingMapper.insert(created);
                    return created;
                }

                boolean externalChanged = !Objects.equals(existing.getExternalId(), externalId);
                LambdaUpdateWrapper<AnimeExternalMapping> update = new LambdaUpdateWrapper<AnimeExternalMapping>()
                        .eq(AnimeExternalMapping::getId, existing.getId())
                        .set(AnimeExternalMapping::getExternalId, externalId)
                        .set(AnimeExternalMapping::getExternalUrl, externalUrl)
                        .set(AnimeExternalMapping::getAutoSyncEnabled, autoSyncEnabled)
                        .set(AnimeExternalMapping::getUpdatedAt, TimeUtils.utcNow());
                if (externalChanged) {
                    update.set(AnimeExternalMapping::getEpisodeSyncOffset, 0)
                            .set(AnimeExternalMapping::getLastSyncStatus, null)
                            .set(AnimeExternalMapping::getLastSyncError, null)
                            .set(AnimeExternalMapping::getLastSyncedAt, null);
                }
                animeExternalMappingMapper.update(null, update);

                if (externalChanged) {
                    episodeExternalMappingMapper.delete(new LambdaQueryWrapper<EpisodeExternalMapping>()
                            .eq(EpisodeExternalMapping::getAnimeId, animeId)
                            .eq(EpisodeExternalMapping::getSource, source));
                }
                return animeExternalMappingMapper.selectById(existing.getId());
            });
            return AnimeExternalMappingVO.of(saved);
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(AnimeApiCode.EXTERNAL_ANIME_ALREADY_IMPORTED);
        }
    }

    @Override
    public void deleteMapping(Long animeId, ExternalSource source) {
        ExternalSource resolved = source != null ? source : ExternalSource.BANGUMI;
        transactionTemplate.executeWithoutResult(status -> {
            requireActiveAnimeExists(animeId);
            int deleted = animeExternalMappingMapper.delete(new LambdaQueryWrapper<AnimeExternalMapping>()
                    .eq(AnimeExternalMapping::getAnimeId, animeId)
                    .eq(AnimeExternalMapping::getSource, resolved));
            if (deleted == 0) {
                throw new BusinessException(AnimeApiCode.EXTERNAL_MAPPING_NOT_FOUND);
            }
            episodeExternalMappingMapper.delete(new LambdaQueryWrapper<EpisodeExternalMapping>()
                    .eq(EpisodeExternalMapping::getAnimeId, animeId)
                    .eq(EpisodeExternalMapping::getSource, resolved));
        });
    }

    private Map<String, Long> findImportedAnimeIds(ExternalSource source, Collection<String> externalIds) {
        if (externalIds == null || externalIds.isEmpty()) {
            return Map.of();
        }
        List<String> distinctIds = externalIds.stream().filter(StringUtils::hasText).distinct().toList();
        if (distinctIds.isEmpty()) {
            return Map.of();
        }
        return animeExternalMappingMapper.selectList(new LambdaQueryWrapper<AnimeExternalMapping>()
                .select(AnimeExternalMapping::getExternalId, AnimeExternalMapping::getAnimeId)
                .eq(AnimeExternalMapping::getSource, source)
                .in(AnimeExternalMapping::getExternalId, distinctIds))
                .stream()
                .collect(Collectors.toMap(
                        AnimeExternalMapping::getExternalId,
                        AnimeExternalMapping::getAnimeId,
                        (first, second) -> first));
    }

    private void requireActiveAnimeExists(Long animeId) {
        if (!animeMapper.exists(new LambdaQueryWrapper<Anime>()
                .eq(Anime::getId, animeId)
                .isNull(Anime::getDeletedAt))) {
            throw new BusinessException(AnimeApiCode.ANIME_NOT_FOUND);
        }
    }

    private String defaultExternalUrl(ExternalSource source, String externalId) {
        return switch (source) {
            case BANGUMI -> "https://bgm.tv/subject/" + externalId;
        };
    }
}
