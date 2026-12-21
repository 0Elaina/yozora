package com.nep.yozora.anime.catalog.support;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.nep.yozora.anime.api.model.enums.EpisodeType;
import com.nep.yozora.anime.catalog.mapper.AnimeTagMapper;
import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.anime.catalog.model.entity.AnimeTag;
import com.nep.yozora.anime.category.mapper.CategoryMapper;
import com.nep.yozora.anime.category.model.entity.Category;
import com.nep.yozora.anime.episode.mapper.EpisodeMapper;
import com.nep.yozora.anime.episode.mapper.model.AnimeEpisodeCount;
import com.nep.yozora.anime.episode.model.enums.EpisodePublishStatus;
import com.nep.yozora.anime.tag.mapper.TagMapper;
import com.nep.yozora.anime.tag.model.entity.Tag;
import com.nep.yozora.anime.tag.model.enums.TagStatus;

import lombok.RequiredArgsConstructor;

/**
 * 番剧关联元数据批量加载辅助类（统一复用分类、标签与已上架正片集数查询）
 */
@Component
@RequiredArgsConstructor
public class AnimeCatalogLoader {

    private final CategoryMapper categoryMapper;
    private final AnimeTagMapper animeTagMapper;
    private final TagMapper tagMapper;
    private final EpisodeMapper episodeMapper;

    /**
     * 批量加载番剧所属主分类映射
     *
     * @param animes 番剧实体列表
     * @return 分类 ID 到分类实体的映射
     */
    public Map<Long, Category> loadCategoryMap(List<Anime> animes) {
        if (animes == null || animes.isEmpty()) {
            return Map.of();
        }
        List<Long> categoryIds = animes.stream()
                .map(Anime::getCategoryId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (categoryIds.isEmpty()) {
            return Map.of();
        }
        return categoryMapper.selectByIds(categoryIds).stream()
                .collect(Collectors.toMap(Category::getId, Function.identity()));
    }

    /**
     * 批量加载番剧关联的有序标签列表映射
     *
     * @param animes      番剧实体列表
     * @param enabledOnly 是否仅加载启用状态标签
     * @return 番剧 ID 到有序标签列表的映射
     */
    public Map<Long, List<Tag>> loadTagMap(List<Anime> animes, boolean enabledOnly) {
        if (animes == null || animes.isEmpty()) {
            return Map.of();
        }
        List<Long> animeIds = animes.stream().map(Anime::getId).distinct().toList();
        List<AnimeTag> relations = animeTagMapper.selectList(new LambdaQueryWrapper<AnimeTag>()
                .in(AnimeTag::getAnimeId, animeIds));
        if (relations.isEmpty()) {
            return Map.of();
        }

        List<Long> tagIds = relations.stream().map(AnimeTag::getTagId).distinct().toList();
        List<Tag> tags = tagMapper.selectList(new LambdaQueryWrapper<Tag>()
                .in(Tag::getId, tagIds)
                .eq(enabledOnly, Tag::getStatus, TagStatus.ENABLED)
                .orderByDesc(Tag::getFeatured)
                .orderByAsc(Tag::getSortOrder)
                .orderByAsc(Tag::getId));
        if (tags.isEmpty()) {
            return Map.of();
        }

        Map<Long, Set<Long>> animeTagIdSetMap = new HashMap<>();
        for (AnimeTag relation : relations) {
            animeTagIdSetMap.computeIfAbsent(relation.getAnimeId(), k -> new HashSet<>()).add(relation.getTagId());
        }

        Map<Long, List<Tag>> result = new HashMap<>();
        for (Map.Entry<Long, Set<Long>> entry : animeTagIdSetMap.entrySet()) {
            result.put(entry.getKey(), tags.stream()
                    .filter(tag -> entry.getValue().contains(tag.getId()))
                    .toList());
        }
        return result;
    }

    /**
     * 批量统计番剧已上架正片分集数量
     *
     * @param animeIds 番剧 ID 集合
     * @return 番剧 ID 到已上架正片集数的映射
     */
    public Map<Long, Integer> loadPublishedEpisodeCountMap(List<Long> animeIds) {
        if (animeIds == null || animeIds.isEmpty()) {
            return Map.of();
        }
        List<Long> distinctIds = animeIds.stream().filter(Objects::nonNull).distinct().toList();
        if (distinctIds.isEmpty()) {
            return Map.of();
        }
        return episodeMapper.countByAnimeIds(distinctIds, EpisodePublishStatus.PUBLISHED, EpisodeType.MAIN).stream()
                .collect(Collectors.toMap(AnimeEpisodeCount::animeId, AnimeEpisodeCount::publishedCount));
    }
}
