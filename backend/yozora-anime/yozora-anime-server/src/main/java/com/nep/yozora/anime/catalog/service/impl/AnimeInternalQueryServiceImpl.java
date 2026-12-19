package com.nep.yozora.anime.catalog.service.impl;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.nep.yozora.anime.api.constants.AnimeApiCode;
import com.nep.yozora.anime.api.model.dto.AnimeInternalSummaryDTO;
import com.nep.yozora.anime.catalog.mapper.AnimeMapper;
import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.anime.catalog.model.enums.PublishStatus;
import com.nep.yozora.anime.catalog.service.AnimeInternalQueryService;
import com.nep.yozora.anime.episode.mapper.EpisodeMapper;
import com.nep.yozora.anime.episode.mapper.model.AnimeEpisodeCount;
import com.nep.yozora.anime.episode.model.enums.EpisodePublishStatus;
import com.nep.yozora.anime.episode.model.enums.EpisodeType;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.web.file.FileUrlResolver;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AnimeInternalQueryServiceImpl implements AnimeInternalQueryService {
    private final AnimeMapper animeMapper;
    private final EpisodeMapper episodeMapper;
    private final FileUrlResolver fileUrlResolver;

    /**
     * 获取单个番剧的内部摘要信息
     *
     * @param animeId 番剧ID
     * @return 番剧内部摘要DTO
     */
    @Override
    public AnimeInternalSummaryDTO getInternalAnime(Long animeId) {
        List<AnimeInternalSummaryDTO> items = batchGetInternalAnimes(List.of(animeId));
        if (items.isEmpty()) {
            throw new BusinessException(AnimeApiCode.ANIME_NOT_FOUND);
        }
        return items.getFirst();
    }

    /**
     * 批量获取番剧的内部摘要信息
     *
     * @param animeIds 番剧ID列表
     * @return 番剧内部摘要DTO列表
     */
    @Override
    public List<AnimeInternalSummaryDTO> batchGetInternalAnimes(List<Long> animeIds) {
        if (animeIds == null || animeIds.isEmpty()) {
            return List.of();
        }

        // 去重并批量查询番剧基础信息
        List<Long> distinctIds = animeIds.stream().distinct().toList();
        List<Anime> animes = animeMapper.selectByIds(distinctIds);
        if (animes.isEmpty()) {
            return List.of();
        }

        // 筛选未删除且已发布的番剧ID用于统计剧集数
        List<Long> availableAnimeIds = animes.stream().filter(
                anime -> anime.getDeletedAt() == null && anime.getPublishStatus() == PublishStatus.PUBLISHED)
                .map(Anime::getId).toList();

        // 统计可用番剧的已发布正片集数
        Map<Long, Integer> publishedCountMap = availableAnimeIds.isEmpty() ? Map.of()
                : episodeMapper
                        .countByAnimeIds(availableAnimeIds, EpisodePublishStatus.PUBLISHED, EpisodeType.MAIN)
                        .stream()
                        .collect(Collectors.toMap(
                                AnimeEpisodeCount::animeId, AnimeEpisodeCount::publishedCount));

        // 组装封面地址与已发布集数并转换为DTO
        return animes.stream()
                .map(anime -> anime.toInternalSummaryDTO(
                        fileUrlResolver.resolvePublicUrl(anime.getCoverObjectKey()),
                        publishedCountMap.getOrDefault(anime.getId(), 0)))
                .toList();
    }
}