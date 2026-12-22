package com.nep.yozora.user.service.impl;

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
import com.nep.yozora.user.mapper.UserAccountMapper;
import com.nep.yozora.user.model.dto.UserStatsSummary;
import com.nep.yozora.user.model.vo.UserStatsVO;

@ExtendWith(MockitoExtension.class)
class UserStatsServiceImplTest {

    @Mock
    private UserAccountMapper userAccountMapper;

    private UserStatsServiceImpl userStatsService;

    @BeforeEach
    void setUp() {
        userStatsService = new UserStatsServiceImpl(userAccountMapper);
    }

    @Test
    void returnsAggregatedUserStatsWithZeroFilledDailyRegistrations() {
        LocalDate today = TimeUtils.utcToday();
        LocalDate twoDaysAgo = today.minusDays(2);
        when(userAccountMapper.selectUserStatsSummary(any(), any(), any()))
                .thenReturn(new UserStatsSummary(120L, 110L, 7L, 3L, 5L, 18L));
        when(userAccountMapper.selectDailyRegistrations(any(), any()))
                .thenReturn(List.of(
                        new DailyCountItem(twoDaysAgo, 6L),
                        new DailyCountItem(today, 5L)));

        UserStatsVO stats = userStatsService.getUserStats(3);

        assertThat(stats.totalUsers()).isEqualTo(120L);
        assertThat(stats.activeUsers()).isEqualTo(110L);
        assertThat(stats.bannedUsers()).isEqualTo(7L);
        assertThat(stats.disabledUsers()).isEqualTo(3L);
        assertThat(stats.todayNewUsers()).isEqualTo(5L);
        assertThat(stats.rangeNewUsers()).isEqualTo(18L);
        assertThat(stats.days()).isEqualTo(3);
        assertThat(stats.dailyRegistrations()).containsExactly(
                new DailyCountItem(twoDaysAgo, 6L),
                new DailyCountItem(today.minusDays(1), 0L),
                new DailyCountItem(today, 5L));
    }
}
