package com.nep.yozora.anime.catalog.service.impl;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.nep.yozora.anime.api.constants.AnimeApiCode;
import com.nep.yozora.anime.api.model.dto.AnimeCategoryBriefDTO;
import com.nep.yozora.anime.api.model.dto.AnimeIndexDocumentDTO;
import com.nep.yozora.anime.api.model.dto.AnimeIndexScanRequest;
import com.nep.yozora.anime.api.model.dto.AnimeInternalSummaryDTO;
import com.nep.yozora.anime.api.model.dto.AnimeTagBriefDTO;
import com.nep.yozora.anime.catalog.mapper.AnimeMapper;
import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.anime.catalog.model.enums.PublishStatus;
import com.nep.yozora.anime.catalog.service.AnimeInternalQueryService;
import com.nep.yozora.anime.catalog.support.AnimeCatalogLoader;
import com.nep.yozora.anime.category.model.entity.Category;
import com.nep.yozora.anime.tag.model.entity.Tag;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.web.file.FileUrlResolver;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AnimeInternalQueryServiceImpl implements AnimeInternalQueryService {

    private final AnimeMapper animeMapper;
    private final AnimeCatalogLoader animeCatalogLoader;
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
        List<Long> availableAnimeIds = animes.stream()
                .filter(anime -> anime.getDeletedAt() == null && anime.getPublishStatus() == PublishStatus.PUBLISHED)
                .map(Anime::getId)
                .toList();
        Map<Long, Integer> publishedCountMap = animeCatalogLoader.loadPublishedEpisodeCountMap(availableAnimeIds);

        // 组装封面地址与已发布集数并转换为DTO
        return animes.stream()
                .map(anime -> anime.toInternalSummaryDTO(
                        fileUrlResolver.resolvePublicUrl(anime.getCoverObjectKey()),
                        publishedCountMap.getOrDefault(anime.getId(), 0)))
                .toList();
    }

    /**
     * 批量获取已上架番剧的完整搜索索引文档（未上架或已删除记录自动省略）
     *
     * @param animeIds 番剧ID列表
     * @return 已上架番剧索引文档列表
     */
    @Override
    public List<AnimeIndexDocumentDTO> batchGetSearchDocuments(List<Long> animeIds) {
        if (animeIds == null || animeIds.isEmpty()) {
            return List.of();
        }
        List<Long> distinctIds = animeIds.stream().distinct().toList();
        List<Anime> animes = animeMapper.selectList(new LambdaQueryWrapper<Anime>()
                .in(Anime::getId, distinctIds)
                .isNull(Anime::getDeletedAt)
                .eq(Anime::getPublishStatus, PublishStatus.PUBLISHED));
        return assembleIndexDocuments(animes);
    }

    /**
     * 按主键升序游标扫描已上架番剧的完整搜索索引文档
     *
     * @param request 游标扫描请求
     * @return 按主键升序排列的已上架番剧索引文档列表
     */
    @Override
    public List<AnimeIndexDocumentDTO> scanPublishedSearchDocuments(AnimeIndexScanRequest request) {
        int limit = request.resolvedLimit();
        List<Anime> animes = animeMapper.selectList(new LambdaQueryWrapper<Anime>()
                .isNull(Anime::getDeletedAt)
                .eq(Anime::getPublishStatus, PublishStatus.PUBLISHED)
                .gt(request.afterId() != null, Anime::getId, request.afterId())
                .orderByAsc(Anime::getId)
                .last("LIMIT " + limit));
        return assembleIndexDocuments(animes);
    }

    private List<AnimeIndexDocumentDTO> assembleIndexDocuments(List<Anime> animes) {
        if (animes == null || animes.isEmpty()) {
            return List.of();
        }
        Map<Long, Category> categoryMap = animeCatalogLoader.loadCategoryMap(animes);
        Map<Long, List<Tag>> tagMap = animeCatalogLoader.loadTagMap(animes, true);
        Map<Long, Integer> episodeCountMap = animeCatalogLoader.loadPublishedEpisodeCountMap(
                animes.stream().map(Anime::getId).toList());

        return animes.stream().map(anime -> {
            Category category = categoryMap.get(anime.getCategoryId());
            AnimeCategoryBriefDTO categoryDto = category == null
                    ? null
                    : new AnimeCategoryBriefDTO(category.getId(), category.getCode(), category.getName());
            List<AnimeTagBriefDTO> tagDtos = tagMap.getOrDefault(anime.getId(), List.of()).stream()
                    .map(tag -> new AnimeTagBriefDTO(tag.getId(), tag.getName()))
                    .toList();
            return AnimeIndexDocumentDTO.builder()
                    .id(anime.getId())
                    .title(anime.getTitle())
                    .originalTitle(anime.getOriginalTitle())
                    .aliases(anime.getAliases() == null ? List.of() : anime.getAliases())
                    .summary(anime.getSummary())
                    .coverObjectKey(anime.getCoverObjectKey())
                    .category(categoryDto)
                    .tags(tagDtos)
                    .studio(anime.getStudio())
                    .region(anime.getRegion())
                    .releaseDate(anime.getReleaseDate())
                    .releaseYear(anime.getReleaseYear())
                    .releaseSeason(anime.getReleaseSeason())
                    .broadcastWeekday(anime.getBroadcastWeekday())
                    .totalEpisodes(anime.getTotalEpisodes())
                    .publishedEpisodeCount(episodeCountMap.getOrDefault(anime.getId(), 0))
                    .broadcastStatus(anime.getBroadcastStatus())
                    .createdAt(anime.getCreatedAt())
                    .updatedAt(anime.getUpdatedAt())
                    .build();
        }).toList();
    }
}
