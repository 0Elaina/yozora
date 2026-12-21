package com.nep.yozora.interaction.stats.service.impl;

import java.util.List;

import org.springframework.stereotype.Service;

import com.nep.yozora.interaction.api.model.dto.AnimeStatsInternalDTO;
import com.nep.yozora.interaction.stats.mapper.AnimeStatsMapper;
import com.nep.yozora.interaction.stats.model.entity.AnimeStats;
import com.nep.yozora.interaction.stats.service.AnimeStatsInternalQueryService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AnimeStatsInternalQueryServiceImpl implements AnimeStatsInternalQueryService {

    private final AnimeStatsMapper animeStatsMapper;

    /**
     * 按番剧 ID 集合批量查询互动统计快照（不存在统计行时省略）
     *
     * @param animeIds 番剧 ID 列表
     * @return 番剧互动统计快照列表
     */
    @Override
    public List<AnimeStatsInternalDTO> batchGetAnimeStats(List<Long> animeIds) {
        if (animeIds == null || animeIds.isEmpty()) {
            return List.of();
        }
        List<Long> distinctIds = animeIds.stream().distinct().toList();
        List<AnimeStats> records = animeStatsMapper.selectByIds(distinctIds);
        if (records.isEmpty()) {
            return List.of();
        }
        return records.stream()
                .map(stats -> AnimeStatsInternalDTO.builder()
                        .animeId(stats.getAnimeId())
                        .favoriteCount(stats.getFavoriteCount() != null ? stats.getFavoriteCount() : 0)
                        .danmakuCount(stats.getDanmakuCount() != null ? stats.getDanmakuCount() : 0)
                        .ratingCount(stats.getRatingCount() != null ? stats.getRatingCount() : 0)
                        .ratingSum(stats.getRatingSum() != null ? stats.getRatingSum() : 0L)
                        .commentCount(stats.getCommentCount() != null ? stats.getCommentCount() : 0)
                        .build())
                .toList();
    }
}
