package com.nep.yozora.interaction.overview.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.nep.yozora.interaction.favorite.mapper.UserFavoriteMapper;
import com.nep.yozora.interaction.overview.model.vo.AnimeInteractionOverviewVO;
import com.nep.yozora.interaction.stats.mapper.AnimeStatsMapper;
import com.nep.yozora.interaction.stats.model.entity.AnimeStats;
import com.nep.yozora.interaction.watch.mapper.WatchHistoryMapper;

@ExtendWith(MockitoExtension.class)
class AnimeOverviewServiceImplTest {

    @Mock
    private AnimeStatsMapper animeStatsMapper;

    @Mock
    private UserFavoriteMapper userFavoriteMapper;

    @Mock
    private WatchHistoryMapper watchHistoryMapper;

    private AnimeOverviewServiceImpl overviewService;

    @BeforeEach
    void setUp() {
        overviewService = new AnimeOverviewServiceImpl(animeStatsMapper, userFavoriteMapper, watchHistoryMapper);
    }

    @Test
    void getAnimeOverviewReturnsFavoriteAndDanmakuCounts() {
        AnimeStats stats = new AnimeStats();
        stats.setAnimeId(10L);
        stats.setFavoriteCount(12);
        stats.setDanmakuCount(45);
        when(animeStatsMapper.selectById(10L)).thenReturn(stats);
        when(userFavoriteMapper.exists(any())).thenReturn(true);
        when(watchHistoryMapper.selectOne(any())).thenReturn(null);

        AnimeInteractionOverviewVO overview = overviewService.getAnimeOverview(10L, 1001L);

        assertThat(overview.animeId()).isEqualTo("10");
        assertThat(overview.favoriteCount()).isEqualTo(12);
        assertThat(overview.danmakuCount()).isEqualTo(45);
        assertThat(overview.favorited()).isTrue();
        assertThat(overview.lastWatched()).isNull();
    }

    @Test
    void getAnimeOverviewDefaultsCountsToZeroWhenStatsMissing() {
        when(animeStatsMapper.selectById(10L)).thenReturn(null);

        AnimeInteractionOverviewVO overview = overviewService.getAnimeOverview(10L, null);

        assertThat(overview.favoriteCount()).isZero();
        assertThat(overview.danmakuCount()).isZero();
        assertThat(overview.favorited()).isNull();
        assertThat(overview.lastWatched()).isNull();
    }
}
