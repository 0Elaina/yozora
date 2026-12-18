package com.nep.yozora.anime.catalog.service.impl;

import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.nep.yozora.anime.api.constants.AnimeApiCode;
import com.nep.yozora.anime.catalog.constants.CatalogRedisConstants;
import com.nep.yozora.anime.catalog.mapper.AnimeMapper;
import com.nep.yozora.anime.catalog.mapper.AnimeTagMapper;
import com.nep.yozora.anime.catalog.model.dto.AnimePageQuery;
import com.nep.yozora.anime.catalog.model.dto.AnimePublicQuery;
import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.anime.catalog.model.entity.AnimeTag;
import com.nep.yozora.anime.catalog.model.enums.AnimeSortBy;
import com.nep.yozora.anime.catalog.model.enums.PublishStatus;
import com.nep.yozora.anime.catalog.model.vo.AnimeCalendarDayVO;
import com.nep.yozora.anime.catalog.model.vo.AnimeCategoryBriefVO;
import com.nep.yozora.anime.catalog.model.vo.AnimeDetailVO;
import com.nep.yozora.anime.catalog.model.vo.AnimeListVO;
import com.nep.yozora.anime.catalog.model.vo.AnimeManageDetailVO;
import com.nep.yozora.anime.catalog.model.vo.AnimeManageListVO;
import com.nep.yozora.anime.catalog.model.vo.AnimeTagBriefVO;
import com.nep.yozora.anime.catalog.service.AnimeQueryService;
import com.nep.yozora.anime.category.mapper.CategoryMapper;
import com.nep.yozora.anime.category.model.entity.Category;
import com.nep.yozora.anime.common.config.properties.AnimeCacheProperties;
import com.nep.yozora.anime.episode.mapper.EpisodeMapper;
import com.nep.yozora.anime.episode.mapper.model.AnimeEpisodeCount;
import com.nep.yozora.anime.episode.model.enums.EpisodePublishStatus;
import com.nep.yozora.anime.episode.model.enums.EpisodeType;
import com.nep.yozora.anime.tag.mapper.TagMapper;
import com.nep.yozora.anime.tag.model.entity.Tag;
import com.nep.yozora.anime.tag.model.enums.TagStatus;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.common.core.utils.SqlUtils;
import com.nep.yozora.common.mybatis.utils.PageUtils;
import com.nep.yozora.common.redis.helper.RedisHelper;
import com.nep.yozora.common.web.file.FileUrlResolver;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AnimeQueryServiceImpl implements AnimeQueryService {
    private final AnimeMapper animeMapper;
    private final AnimeTagMapper animeTagMapper;
    private final CategoryMapper categoryMapper;
    private final FileUrlResolver fileUrlResolver;
    private final RedisHelper redisHelper;
    private final AnimeCacheProperties animeCacheProperties;
    private final TagMapper tagMapper;
    private final EpisodeMapper episodeMapper;

    /**
     * 按公开检索条件分页查询番剧列表
     *
     * @param query 番剧公开检索查询参数
     * @return 番剧列表分页结果
     */
    @Override
    public PageResult<AnimeListVO> pagePublicAnimes(AnimePublicQuery query) {
        // 对标签 ID 筛选条件去重
        List<Long> tagIds = List.of();
        if (query.getTagIds() != null) {
            tagIds = query.getTagIds().stream().distinct().toList();
        }

        // 设置默认排序方式并执行公开分页查询
        AnimeSortBy sort = query.getSort() != null ? query.getSort() : AnimeSortBy.LATEST;
        IPage<Anime> page = animeMapper.selectPublicPage(PageUtils.toPage(query), query, tagIds, tagIds.size(), sort);

        // 查询结果为空时直接返回空分页结果
        List<Anime> records = page.getRecords();
        if (records == null || records.isEmpty()) {
            return new PageResult<>(List.of(), page.getTotal(), page.getCurrent(), page.getSize());
        }

        // 批量加载关联的分类、启用状态的标签及已发布正片剧集数
        Map<Long, AnimeCategoryBriefVO> categoryMap = loadCategoryMap(records);
        Map<Long, List<AnimeTagBriefVO>> tagMap = loadTagMap(records, true);
        Map<Long, Integer> publishedEpisodeCountMap = loadPublishedEpisodeCountMap(records);

        // 组装封面地址、分类、标签与剧集数并转换为列表视图对象
        return PageUtils.of(page,
                anime -> AnimeListVO.of(
                        anime,
                        fileUrlResolver.resolvePublicUrl(anime.getCoverObjectKey()),
                        categoryMap.get(anime.getCategoryId()),
                        tagMap.getOrDefault(anime.getId(), List.of()),
                        publishedEpisodeCountMap.getOrDefault(anime.getId(), 0)));
    }

    /**
     * 根据番剧 ID 获取公开番剧详情信息
     *
     * @param animeId 番剧 ID
     * @return 番剧详情视图对象
     */
    @Override
    public AnimeDetailVO getPublicAnimeDetail(Long animeId) {
        // 优先从缓存获取番剧详情
        String cacheKey = CatalogRedisConstants.detailKey(animeId);
        Optional<AnimeDetailVO> cached = redisHelper.getJson(cacheKey, AnimeDetailVO.class);
        if (cached.isPresent()) {
            return cached.get();
        }

        // 查询未删除且已发布的番剧记录，不存在时抛出异常
        Anime anime = animeMapper.selectOne(new LambdaQueryWrapper<Anime>()
                .eq(Anime::getId, animeId)
                .isNull(Anime::getDeletedAt)
                .eq(Anime::getPublishStatus, PublishStatus.PUBLISHED));
        if (anime == null) {
            throw new BusinessException(AnimeApiCode.ANIME_NOT_FOUND);
        }

        // 加载番剧关联的分类、启用状态的标签及已发布正片剧集数
        AnimeCategoryBriefVO category = loadCategoryMap(List.of(anime)).get(anime.getCategoryId());
        List<AnimeTagBriefVO> tags = loadTagMap(List.of(anime), true).getOrDefault(animeId, List.of());
        int publishedEpisodeCount = loadPublishedEpisodeCountMap(List.of(anime)).getOrDefault(animeId, 0);

        // 解析封面与横幅地址并组装详情视图对象，回填缓存后返回
        AnimeDetailVO detail = AnimeDetailVO.of(
                anime,
                fileUrlResolver.resolvePublicUrl(anime.getCoverObjectKey()),
                fileUrlResolver.resolvePublicUrl(anime.getBannerObjectKey()),
                category,
                tags,
                publishedEpisodeCount);
        redisHelper.setJson(cacheKey, detail, animeCacheProperties.detailTtl());
        return detail;
    }

    /**
     * 查询按星期分组的追番日历列表，优先读取缓存
     *
     * @return 追番日历按天分组视图列表
     */
    @Override
    public List<AnimeCalendarDayVO> listCalendar() {
        // 优先从 Redis 缓存获取追番日历数据
        Optional<List<AnimeCalendarDayVO>> cached = redisHelper.getJsonList(
                CatalogRedisConstants.CALENDAR_KEY,
                AnimeCalendarDayVO.class);
        if (cached.isPresent()) {
            return cached.get();
        }

        // 查询追番日历番剧并批量加载分类、启用状态的标签及已发布正片剧集数
        List<Anime> animes = animeMapper.selectCalendarAnimes();
        Map<Long, AnimeCategoryBriefVO> categoryMap = loadCategoryMap(animes);
        Map<Long, List<AnimeTagBriefVO>> tagMap = loadTagMap(animes, true);
        Map<Long, Integer> publishedEpisodeCountMap = loadPublishedEpisodeCountMap(animes);

        // 按播出星期分组并转换为番剧列表视图对象
        Map<DayOfWeek, List<AnimeListVO>> grouped = new HashMap<>();
        for (Anime anime : animes) {
            AnimeListVO item = AnimeListVO.of(
                    anime,
                    fileUrlResolver.resolvePublicUrl(anime.getCoverObjectKey()),
                    categoryMap.get(anime.getCategoryId()),
                    tagMap.getOrDefault(anime.getId(), List.of()),
                    publishedEpisodeCountMap.getOrDefault(anime.getId(), 0));
            grouped.computeIfAbsent(anime.getBroadcastWeekday(), k -> new ArrayList<>()).add(item);
        }

        // 按周一至周日顺序组装日历视图，回填缓存后返回
        List<AnimeCalendarDayVO> calendar = Arrays.stream(DayOfWeek.values())
                .map(day -> new AnimeCalendarDayVO(day, grouped.getOrDefault(day, List.of()))).toList();
        redisHelper.setJson(CatalogRedisConstants.CALENDAR_KEY, calendar, animeCacheProperties.calendarTtl());
        return calendar;
    }

    /**
     * 分页查询管理端番剧列表
     *
     * @param query 番剧分页查询参数
     * @return 管理端番剧列表分页结果
     */
    @Override
    public PageResult<AnimeManageListVO> pageManageAnimes(AnimePageQuery query) {
        // 构建基础过滤条件，排除已删除记录并按分类、状态、地区与发行时间可选筛选
        LambdaQueryWrapper<Anime> wrapper = new LambdaQueryWrapper<Anime>()
                .isNull(Anime::getDeletedAt)
                .eq(query.getCategoryId() != null, Anime::getCategoryId, query.getCategoryId())
                .eq(query.getPublishStatus() != null, Anime::getPublishStatus, query.getPublishStatus())
                .eq(query.getBroadcastStatus() != null, Anime::getBroadcastStatus, query.getBroadcastStatus())
                .eq(query.getRegion() != null, Anime::getRegion, query.getRegion())
                .eq(query.getYear() != null, Anime::getReleaseYear, query.getYear())
                .eq(query.getSeason() != null, Anime::getReleaseSeason, query.getSeason());

        // 存在关键字时按标题、原标题、别名与制作公司模糊匹配
        if (StringUtils.hasText(query.getKeyword())) {
            String pattern = SqlUtils.toContainsLikePattern(query.getKeyword());
            wrapper.and(w -> w.apply(SqlUtils.likeSql("title"), pattern)
                    .or().apply(SqlUtils.likeSql("original_title"), pattern)
                    .or().apply(SqlUtils.likeSql("aliases::text"), pattern)
                    .or().apply(SqlUtils.likeSql("studio"), pattern));
        }

        // 按创建时间与 ID 降序排列
        wrapper.orderByDesc(Anime::getCreatedAt)
                .orderByDesc(Anime::getId);

        // 执行分页查询，结果为空时直接返回空分页对象
        IPage<Anime> page = animeMapper.selectPage(PageUtils.toPage(query), wrapper);
        List<Anime> records = page.getRecords();
        if (records == null || records.isEmpty()) {
            return new PageResult<>(List.of(), page.getTotal(), page.getCurrent(), page.getSize());
        }

        Map<Long, AnimeCategoryBriefVO> categoryMap = loadCategoryMap(records);
        Map<Long, List<AnimeTagBriefVO>> tagMap = loadTagMap(records, false);

        // 解析封面地址并组装分类与标签数据，转换为管理端列表视图对象
        return PageUtils.of(page, anime -> AnimeManageListVO.of(
                anime,
                fileUrlResolver.resolvePublicUrl(anime.getCoverObjectKey()),
                categoryMap.get(anime.getCategoryId()),
                tagMap.getOrDefault(anime.getId(), List.of())));
    }

    /**
     * 根据番剧 ID 获取管理端番剧详情信息
     *
     * @param animeId 番剧 ID
     * @return 番剧详情视图对象
     */
    @Override
    public AnimeManageDetailVO getManageAnimeDetail(Long animeId) {
        // 查询未删除的番剧记录，不存在时抛出异常
        Anime anime = animeMapper.selectOne(new LambdaQueryWrapper<Anime>()
                .eq(Anime::getId, animeId)
                .isNull(Anime::getDeletedAt));
        if (anime == null) {
            throw new BusinessException(AnimeApiCode.ANIME_NOT_FOUND);
        }

        // 解析封面与横幅地址，加载关联分类与全量标签并组装详情视图对象
        return AnimeManageDetailVO.of(
                anime,
                fileUrlResolver.resolvePublicUrl(anime.getCoverObjectKey()),
                fileUrlResolver.resolvePublicUrl(anime.getBannerObjectKey()),
                loadCategoryMap(List.of(anime)).get(anime.getCategoryId()),
                loadTagMap(List.of(anime), false).getOrDefault(animeId, List.of()));
    }

    /**
     * 批量加载番剧对应的分类简要信息映射
     *
     * @param animes 番剧实体列表
     * @return 分类 ID 到分类简要视图对象的映射
     */
    private Map<Long, AnimeCategoryBriefVO> loadCategoryMap(List<Anime> animes) {
        // 番剧列表为空时直接返回空映射
        if (animes == null || animes.isEmpty()) {
            return Map.of();
        }

        // 提取非空且去重后的分类 ID 列表
        List<Long> categoryIds = animes.stream().map(Anime::getCategoryId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (categoryIds.isEmpty()) {
            return Map.of();
        }

        // 批量查询分类并转换为 ID 到简要视图对象的映射
        List<Category> categories = categoryMapper.selectByIds(categoryIds);
        return categories.stream()
                .collect(Collectors.toMap(Category::getId, AnimeCategoryBriefVO::of));
    }

    /**
     * 批量加载番剧对应的标签简要信息列表映射
     *
     * @param animes      番剧实体列表
     * @param enabledOnly 是否仅加载启用状态的标签
     * @return 番剧 ID 到有序标签简要视图对象列表的映射
     */
    private Map<Long, List<AnimeTagBriefVO>> loadTagMap(List<Anime> animes, boolean enabledOnly) {
        // 番剧列表为空时直接返回空映射
        if (animes == null || animes.isEmpty()) {
            return Map.of();
        }

        // 提取番剧 ID 并批量查询番剧与标签的关联关系
        List<Long> animeIds = animes.stream().map(Anime::getId).toList();
        List<AnimeTag> relations = animeTagMapper.selectList(new LambdaQueryWrapper<AnimeTag>()
                .in(AnimeTag::getAnimeId, animeIds));
        if (relations.isEmpty()) {
            return Map.of();
        }

        // 去重提取标签 ID，按推荐降序、排序值升序及 ID 升序查询标签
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

        // 按番剧 ID 聚合其关联的标签 ID 集合
        Map<Long, Set<Long>> animeTagIdSetMap = new HashMap<>();
        for (AnimeTag relation : relations) {
            animeTagIdSetMap.computeIfAbsent(relation.getAnimeId(), k -> new HashSet<>()).add(relation.getTagId());
        }

        // 按已排序的标签顺序过滤并组装各番剧的标签视图列表
        Map<Long, List<AnimeTagBriefVO>> result = new HashMap<>();
        for (Map.Entry<Long, Set<Long>> entry : animeTagIdSetMap.entrySet()) {
            result.put(entry.getKey(),
                    tags.stream()
                            .filter(tag -> entry.getValue().contains(tag.getId()))
                            .map(AnimeTagBriefVO::of)
                            .toList());
        }
        return result;
    }

    /**
     * 批量加载番剧已发布正片剧集数量映射
     *
     * @param animes 番剧列表
     * @return 番剧ID到已发布正片剧集数量的映射
     */
    private Map<Long, Integer> loadPublishedEpisodeCountMap(List<Anime> animes) {
        // 番剧列表为空时直接返回空映射
        if (animes == null || animes.isEmpty()) {
            return Map.of();
        }
        // 提取去重后的番剧ID列表
        List<Long> animeIds = animes.stream().map(Anime::getId).distinct().toList();

        // 批量统计各番剧已发布的正片剧集数量
        List<AnimeEpisodeCount> animeEpisodeCount = episodeMapper.countByAnimeIds(
                animeIds,
                EpisodePublishStatus.PUBLISHED,
                EpisodeType.MAIN);
        // 转换为番剧ID与数量的映射关系
        return animeEpisodeCount.stream()
                .collect(Collectors.toMap(AnimeEpisodeCount::animeId, AnimeEpisodeCount::publishedCount));
    }

}
