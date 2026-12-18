package com.nep.yozora.anime.episode.service.impl;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.nep.yozora.anime.api.constants.AnimeApiCode;
import com.nep.yozora.anime.catalog.mapper.AnimeMapper;
import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.anime.catalog.model.enums.PublishStatus;
import com.nep.yozora.anime.common.config.properties.AnimeCacheProperties;
import com.nep.yozora.anime.episode.constants.EpisodeRedisConstants;
import com.nep.yozora.anime.episode.mapper.EpisodeMapper;
import com.nep.yozora.anime.episode.model.dto.EpisodeManageQuery;
import com.nep.yozora.anime.episode.model.entity.Episode;
import com.nep.yozora.anime.episode.model.enums.EpisodePublishStatus;
import com.nep.yozora.anime.episode.model.enums.EpisodeType;
import com.nep.yozora.anime.episode.model.vo.EpisodeDetailVO;
import com.nep.yozora.anime.episode.model.vo.EpisodeListVO;
import com.nep.yozora.anime.episode.model.vo.EpisodeManageDetailVO;
import com.nep.yozora.anime.episode.model.vo.EpisodeManageListVO;
import com.nep.yozora.anime.episode.service.EpisodeQueryService;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.utils.SqlUtils;
import com.nep.yozora.common.redis.helper.RedisHelper;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class EpisodeQueryServiceImpl implements EpisodeQueryService {
    private final EpisodeMapper episodeMapper;
    private final AnimeMapper animeMapper;
    private final RedisHelper redisHelper;
    private final AnimeCacheProperties animeCacheProperties;

    /**
     * 查询指定番剧下的公开剧集列表
     *
     * @param animeId     番剧ID
     * @param episodeType 剧集类型，为 null 时返回全部类型
     * @return 剧集列表视图对象
     */
    @Override
    public List<EpisodeListVO> listPublicEpisodes(Long animeId, EpisodeType episodeType) {
        // 优先从缓存获取该番剧的全部公开剧集
        String cacheKey = EpisodeRedisConstants.listKey(animeId);
        Optional<List<EpisodeListVO>> cached = redisHelper.getJsonList(cacheKey, EpisodeListVO.class);

        List<EpisodeListVO> allEpisodes;
        if (cached.isPresent()) {
            allEpisodes = cached.get();
        } else {
            // 缓存未命中时校验番剧是否存在且已发布
            boolean exist = animeMapper.exists(new LambdaQueryWrapper<Anime>()
                    .eq(Anime::getId, animeId)
                    .isNull(Anime::getDeletedAt)
                    .eq(Anime::getPublishStatus, PublishStatus.PUBLISHED));
            if (!exist) {
                throw new BusinessException(AnimeApiCode.ANIME_NOT_FOUND);
            }

            // 查询未删除且已发布的剧集并按排序值与主键升序排列
            List<Episode> episodes = episodeMapper.selectList(new LambdaQueryWrapper<Episode>()
                    .eq(Episode::getAnimeId, animeId)
                    .isNull(Episode::getDeletedAt)
                    .eq(Episode::getPublishStatus, EpisodePublishStatus.PUBLISHED)
                    .orderByAsc(Episode::getSortOrder)
                    .orderByAsc(Episode::getId));
            allEpisodes = episodes.stream().map(episode -> EpisodeListVO.of(episode, null)).toList();

            // 写入缓存
            redisHelper.setJson(cacheKey, allEpisodes, animeCacheProperties.detailTtl());
        }

        // 未指定类型时直接返回全部剧集
        if (episodeType == null) {
            return allEpisodes;
        }

        // 按指定剧集类型过滤
        return allEpisodes.stream().filter(item -> episodeType == item.episodeType()).toList();
    }

    /**
     * 查询公开剧集详情
     *
     * @param episodeId 剧集ID
     * @return 剧集详情视图对象
     */
    @Override
    public EpisodeDetailVO getPublicEpisodeDetail(Long episodeId) {
        // 优先从缓存获取剧集详情
        String cacheKey = EpisodeRedisConstants.detailKey(episodeId);
        Optional<EpisodeDetailVO> cached = redisHelper.getJson(cacheKey, EpisodeDetailVO.class);
        if (cached.isPresent()) {
            return cached.get();
        }

        // 查询未删除且已发布的剧集记录
        Episode episode = episodeMapper.selectOne(new LambdaQueryWrapper<Episode>()
                .eq(Episode::getId, episodeId)
                .isNull(Episode::getDeletedAt)
                .eq(Episode::getPublishStatus, EpisodePublishStatus.PUBLISHED));
        if (episode == null) {
            throw new BusinessException(AnimeApiCode.EPISODE_NOT_FOUND);
        }

        // 校验所属番剧是否存在且已发布
        boolean animeExist = animeMapper.exists(new LambdaQueryWrapper<Anime>()
                .eq(Anime::getId, episode.getAnimeId())
                .isNull(Anime::getDeletedAt)
                .eq(Anime::getPublishStatus, PublishStatus.PUBLISHED));
        if (!animeExist) {
            throw new BusinessException(AnimeApiCode.EPISODE_NOT_FOUND);
        }

        // 转换为视图对象并写入缓存
        EpisodeDetailVO detail = EpisodeDetailVO.of(episode, null);
        redisHelper.setJson(cacheKey, detail, animeCacheProperties.detailTtl());
        return detail;
    }

    /**
     * 查询管理端指定番剧下的剧集列表
     *
     * @param animeId 番剧ID
     * @param query   查询条件，为 null 时不附加筛选
     * @return 管理端剧集列表视图对象
     */
    @Override
    public List<EpisodeManageListVO> listManageEpisodes(Long animeId, EpisodeManageQuery query) {
        // 校验番剧是否存在且未删除
        if (!animeMapper.exists(new LambdaQueryWrapper<Anime>()
                .eq(Anime::getId, animeId)
                .isNull(Anime::getDeletedAt))) {
            throw new BusinessException(AnimeApiCode.ANIME_NOT_FOUND);
        }

        // 构建基础查询条件
        LambdaQueryWrapper<Episode> wrapper = new LambdaQueryWrapper<Episode>()
                .eq(Episode::getAnimeId, animeId)
                .isNull(Episode::getDeletedAt);

        if (query != null) {
            // 按剧集类型与发布状态筛选
            wrapper.eq(query.getEpisodeType() != null, Episode::getEpisodeType, query.getEpisodeType());
            wrapper.eq(query.getPublishStatus() != null, Episode::getPublishStatus, query.getPublishStatus());

            // 按关键词模糊匹配集数、标题或原标题
            if (StringUtils.hasText(query.getKeyword())) {
                String pattern = SqlUtils.toContainsLikePattern(query.getKeyword());
                wrapper.and(
                        w -> w.apply(SqlUtils.likeSql("episode_number"), pattern)
                                .or()
                                .apply(SqlUtils.likeSql("title"), pattern)
                                .or()
                                .apply(SqlUtils.likeSql("original_title"), pattern));
            }
        }

        // 按排序值与主键升序排列
        wrapper.orderByAsc(Episode::getSortOrder);
        wrapper.orderByAsc(Episode::getId);

        // 查询并转换为管理端视图对象列表
        List<Episode> episodes = episodeMapper.selectList(wrapper);
        return episodes.stream().map(episode -> EpisodeManageListVO.of(episode, null)).toList();
    }

    /**
     * 查询管理端剧集详情
     *
     * @param episodeId 剧集ID
     * @return 管理端剧集详情视图对象
     */
    @Override
    public EpisodeManageDetailVO getManageEpisodeDetail(Long episodeId) {
        // 查询未删除的剧集记录
        Episode episode = episodeMapper.selectOne(new LambdaQueryWrapper<Episode>()
                .eq(Episode::getId, episodeId)
                .isNull(Episode::getDeletedAt));
        if (episode == null) {
            throw new BusinessException(AnimeApiCode.EPISODE_NOT_FOUND);
        }

        // 校验所属番剧是否存在且未删除
        if (!animeMapper.exists(new LambdaQueryWrapper<Anime>()
                .eq(Anime::getId, episode.getAnimeId())
                .isNull(Anime::getDeletedAt))) {
            throw new BusinessException(AnimeApiCode.EPISODE_NOT_FOUND);
        }

        // 转换为管理端详情视图对象
        return EpisodeManageDetailVO.of(episode, null);
    }

}
