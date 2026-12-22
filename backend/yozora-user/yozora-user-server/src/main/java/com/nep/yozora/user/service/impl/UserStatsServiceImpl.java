package com.nep.yozora.user.service.impl;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.nep.yozora.common.core.response.DailyCountItem;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.user.mapper.UserAccountMapper;
import com.nep.yozora.user.model.dto.UserStatsSummary;
import com.nep.yozora.user.model.vo.UserStatsVO;
import com.nep.yozora.user.service.UserStatsService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class UserStatsServiceImpl implements UserStatsService {

    private final UserAccountMapper userAccountMapper;

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public UserStatsVO getUserStats(int days) {
        List<LocalDate> dates = TimeUtils.recentUtcDates(days);
        LocalDate today = dates.getLast();
        OffsetDateTime rangeStart = TimeUtils.startOfUtcDay(dates.getFirst());
        OffsetDateTime rangeEnd = TimeUtils.startOfUtcDay(today.plusDays(1));

        UserStatsSummary summary = userAccountMapper.selectUserStatsSummary();
        UserStatsSummary safeSummary = summary != null ? summary : UserStatsSummary.empty();
        List<DailyCountItem> dailyRegistrations = TimeUtils.fillDailyCounts(
                dates, userAccountMapper.selectDailyRegistrations(rangeStart, rangeEnd));

        long todayNewUsers = dailyRegistrations.getLast().count();
        long rangeNewUsers = dailyRegistrations.stream()
                .mapToLong(DailyCountItem::count)
                .sum();

        return new UserStatsVO(
                safeSummary.totalUsers(),
                safeSummary.activeUsers(),
                safeSummary.bannedUsers(),
                safeSummary.disabledUsers(),
                todayNewUsers,
                rangeNewUsers,
                days,
                dailyRegistrations);
    }
}
