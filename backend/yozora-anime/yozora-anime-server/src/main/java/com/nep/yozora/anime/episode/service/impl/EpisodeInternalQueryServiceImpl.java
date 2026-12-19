package com.nep.yozora.anime.episode.service.impl;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.nep.yozora.anime.api.constants.AnimeApiCode;
import com.nep.yozora.anime.api.model.dto.EpisodeInternalSummaryDTO;
import com.nep.yozora.anime.catalog.mapper.AnimeMapper;
import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.anime.catalog.model.enums.PublishStatus;
import com.nep.yozora.anime.episode.mapper.EpisodeMapper;
import com.nep.yozora.anime.episode.mapper.EpisodeVideoMapper;
import com.nep.yozora.anime.episode.model.entity.Episode;
import com.nep.yozora.anime.episode.model.entity.EpisodeVideo;
import com.nep.yozora.anime.episode.model.enums.EpisodePublishStatus;
import com.nep.yozora.anime.episode.model.enums.EpisodeVideoStatus;
import com.nep.yozora.anime.episode.service.EpisodeInternalQueryService;
import com.nep.yozora.common.core.exception.BusinessException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class EpisodeInternalQueryServiceImpl implements EpisodeInternalQueryService {
    private final EpisodeMapper episodeMapper;
    private final AnimeMapper animeMapper;
    private final EpisodeVideoMapper episodeVideoMapper;

    /**
     * 获取单个剧集的内部摘要信息
     *
     * @param episodeId 剧集 ID
     * @return 剧集内部摘要 DTO
     */
    @Override
    public EpisodeInternalSummaryDTO getInternalEpisode(Long episodeId) {
        List<EpisodeInternalSummaryDTO> items = batchGetInternalEpisodes(List.of(episodeId));
        if (items.isEmpty()) {
            throw new BusinessException(AnimeApiCode.EPISODE_NOT_FOUND);
        }
        return items.getFirst();
    }

    /**
     * 批量获取剧集的内部摘要信息
     *
     * @param episodeIds 剧集 ID 列表
     * @return 剧集内部摘要 DTO 列表
     */
    @Override
    public List<EpisodeInternalSummaryDTO> batchGetInternalEpisodes(List<Long> episodeIds) {
        if (episodeIds == null || episodeIds.isEmpty()) {
            return List.of();
        }

        // 去重并批量查询剧集基础信息
        List<Long> distinctIds = episodeIds.stream().distinct().toList();
        List<Episode> episodes = episodeMapper.selectByIds(distinctIds);
        if (episodes.isEmpty()) {
            return List.of();
        }

        // 查询关联番剧中未删除且已发布的可用番剧 ID 集合
        List<Long> animeIds = episodes.stream()
                .map(Episode::getAnimeId)
                .distinct()
                .toList();
        Set<Long> availableAnimeIds = animeMapper.selectList(new LambdaQueryWrapper<Anime>()
                .select(Anime::getId)
                .in(Anime::getId, animeIds)
                .isNull(Anime::getDeletedAt)
                .eq(Anime::getPublishStatus, PublishStatus.PUBLISHED))
                .stream()
                .map(Anime::getId)
                .collect(Collectors.toSet());

        // 提取可用番剧下未删除且已发布剧集的生效视频 ID
        List<Long> activeVideoIds = episodes.stream()
                .filter(ep -> availableAnimeIds.contains(ep.getAnimeId()) &&
                        ep.getActiveVideoId() != null &&
                        ep.getDeletedAt() == null &&
                        ep.getPublishStatus() == EpisodePublishStatus.PUBLISHED)
                .map(Episode::getActiveVideoId)
                .distinct()
                .toList();

        // 批量查询就绪状态的视频时长并构建映射
        Map<Long, Integer> videoDurationMap = activeVideoIds.isEmpty() ? Map.of()
                : episodeVideoMapper.selectList(new LambdaQueryWrapper<EpisodeVideo>()
                        .select(EpisodeVideo::getId, EpisodeVideo::getDurationSeconds)
                        .in(EpisodeVideo::getId, activeVideoIds)
                        .eq(EpisodeVideo::getStatus, EpisodeVideoStatus.READY)
                        .isNull(EpisodeVideo::getDeletedAt))
                        .stream()
                        .filter(video -> video.getDurationSeconds() != null)
                        .collect(Collectors.toMap(EpisodeVideo::getId, EpisodeVideo::getDurationSeconds));

        // 组装番剧可用状态与视频时长并转换为 DTO
        return episodes.stream()
                .map(ep -> {
                    boolean animeAvailable = availableAnimeIds.contains(ep.getAnimeId());
                    Integer durationSeconds = ep.getActiveVideoId() == null ? null
                            : videoDurationMap.get(ep.getActiveVideoId());
                    return ep.toInternalSummaryDTO(animeAvailable, durationSeconds);
                })
                .toList();
    }
}