package com.nep.yozora.interaction.stats.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.nep.yozora.common.core.response.DailyCountItem;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.interaction.stats.mapper.InteractionOverviewStatsMapper;
import com.nep.yozora.interaction.stats.model.dto.InteractionStatsSummary;
import com.nep.yozora.interaction.stats.model.vo.InteractionDailyTrendVO;
import com.nep.yozora.interaction.stats.model.vo.InteractionStatsVO;

@ExtendWith(MockitoExtension.class)
class InteractionStatsServiceImplTest {

    @Mock
    private InteractionOverviewStatsMapper statsMapper;

    private InteractionStatsServiceImpl statsService;

    @BeforeEach
    void setUp() {
        statsService = new InteractionStatsServiceImpl(statsMapper);
    }

    @Test
    void mergesThreeDailyTrendsAndFillsMissingDaysWithZero() {
        LocalDate today = TimeUtils.utcToday();
        LocalDate yesterday = today.minusDays(1);
        LocalDate twoDaysAgo = today.minusDays(2);

        when(statsMapper.selectSummary())
                .thenReturn(new InteractionStatsSummary(88L, 500L, 12L, 45L, 3L, 210L, 9L));
        when(statsMapper.selectDailyDanmakuCounts(any(), any()))
                .thenReturn(List.of(new DailyCountItem(twoDaysAgo, 20L), new DailyCountItem(today, 35L)));
        when(statsMapper.selectDailyReviewCounts(any(), any()))
                .thenReturn(List.of(new DailyCountItem(yesterday, 4L)));
        when(statsMapper.selectDailyCommentCounts(any(), any()))
                .thenReturn(List.of(new DailyCountItem(today, 11L)));

        InteractionStatsVO stats = statsService.getInteractionStats(3);

        assertThat(stats.totalFavorites()).isEqualTo(88L);
        assertThat(stats.normalDanmakus()).isEqualTo(500L);
        assertThat(stats.hiddenDanmakus()).isEqualTo(12L);
        assertThat(stats.normalReviews()).isEqualTo(45L);
        assertThat(stats.blockedReviews()).isEqualTo(3L);
        assertThat(stats.normalComments()).isEqualTo(210L);
        assertThat(stats.blockedComments()).isEqualTo(9L);
        assertThat(stats.days()).isEqualTo(3);
        assertThat(stats.dailyTrends()).containsExactly(
                new InteractionDailyTrendVO(twoDaysAgo, 20L, 0L, 0L),
                new InteractionDailyTrendVO(yesterday, 0L, 4L, 0L),
                new InteractionDailyTrendVO(today, 35L, 0L, 11L));
    }
}
