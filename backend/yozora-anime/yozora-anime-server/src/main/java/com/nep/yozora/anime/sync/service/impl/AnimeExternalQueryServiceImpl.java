package com.nep.yozora.anime.sync.service.impl;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.nep.yozora.anime.api.model.enums.BroadcastStatus;
import com.nep.yozora.anime.common.config.properties.AnimeSyncProperties;
import com.nep.yozora.anime.sync.mapper.AnimeExternalMappingMapper;
import com.nep.yozora.anime.sync.model.dto.ExternalSearchQuery;
import com.nep.yozora.anime.sync.model.entity.AnimeExternalMapping;
import com.nep.yozora.anime.sync.model.enums.ExternalSource;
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
import com.nep.yozora.common.core.response.PageResult;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AnimeExternalQueryServiceImpl implements AnimeExternalQueryService {

    private final AnimeSourceProviderRegistry providerRegistry;
    private final AnimeExternalMappingMapper animeExternalMappingMapper;
    private final SyncTaxonomyResolver taxonomyResolver;
    private final AnimeSyncProperties syncProperties;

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
}
