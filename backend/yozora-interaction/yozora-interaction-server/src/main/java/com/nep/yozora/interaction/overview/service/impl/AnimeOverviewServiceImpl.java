package com.nep.yozora.interaction.overview.service.impl;

import org.springframework.stereotype.Service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.nep.yozora.interaction.favorite.mapper.UserFavoriteMapper;
import com.nep.yozora.interaction.favorite.model.entity.UserFavorite;
import com.nep.yozora.interaction.overview.model.vo.AnimeInteractionOverviewVO;
import com.nep.yozora.interaction.overview.model.vo.LastWatchedVO;
import com.nep.yozora.interaction.overview.service.AnimeOverviewService;
import com.nep.yozora.interaction.stats.mapper.AnimeStatsMapper;
import com.nep.yozora.interaction.stats.model.entity.AnimeStats;
import com.nep.yozora.interaction.watch.mapper.WatchHistoryMapper;
import com.nep.yozora.interaction.watch.model.entity.WatchHistory;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AnimeOverviewServiceImpl implements AnimeOverviewService {
    private final AnimeStatsMapper animeStatsMapper;
    private final UserFavoriteMapper userFavoriteMapper;
    private final WatchHistoryMapper watchHistoryMapper;

    /**
     * 获取指定番剧的互动概览信息
     *
     * @param animeId 番剧 ID
     * @param userId  当前用户 ID，未登录时为 null
     * @return 番剧互动概览 VO
     */
    @Override
    public AnimeInteractionOverviewVO getAnimeOverview(Long animeId, Long userId) {
        // 查询番剧统计信息并获取收藏数与弹幕数
        AnimeStats stats = animeStatsMapper.selectById(animeId);
        int favoriteCount = AnimeStats.getFavoriteCount(stats);
        int danmakuCount = AnimeStats.getDanmakuCount(stats);

        // 已登录时查询当前用户收藏状态与上次观看记录
        Boolean favorited = null;
        LastWatchedVO lastWatched = null;
        if (userId != null) {
            favorited = userFavoriteMapper.exists(new LambdaQueryWrapper<UserFavorite>()
                    .eq(UserFavorite::getUserId, userId)
                    .eq(UserFavorite::getAnimeId, animeId));
            WatchHistory history = watchHistoryMapper.selectOne(new LambdaQueryWrapper<WatchHistory>()
                    .eq(WatchHistory::getUserId, userId)
                    .eq(WatchHistory::getAnimeId, animeId));
            if (history != null) {
                lastWatched = LastWatchedVO.of(history);
            }
        }

        // 组装互动概览视图对象
        return AnimeInteractionOverviewVO.builder()
                .animeId(String.valueOf(animeId))
                .favoriteCount(favoriteCount)
                .danmakuCount(danmakuCount)
                .favorited(favorited)
                .lastWatched(lastWatched)
                .build();
    }

}