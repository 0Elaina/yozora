package com.nep.yozora.interaction.stats.service.impl;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.interaction.stats.mapper.InteractionOverviewStatsMapper;
import com.nep.yozora.interaction.stats.model.dto.InteractionStatsSummary;
import com.nep.yozora.interaction.stats.model.vo.InteractionDailyTrendVO;
import com.nep.yozora.interaction.stats.model.vo.InteractionStatsVO;
import com.nep.yozora.interaction.stats.service.InteractionStatsService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class InteractionStatsServiceImpl implements InteractionStatsService {

    private final InteractionOverviewStatsMapper statsMapper;

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public InteractionStatsVO getInteractionStats(int days) {
        List<LocalDate> dates = TimeUtils.recentUtcDates(days);
        LocalDate today = dates.getLast();
        OffsetDateTime rangeStart = TimeUtils.startOfUtcDay(dates.getFirst());
        OffsetDateTime rangeEnd = TimeUtils.startOfUtcDay(today.plusDays(1));

        InteractionStatsSummary summary = statsMapper.selectSummary();
        InteractionStatsSummary safeSummary = summary != null ? summary : InteractionStatsSummary.empty();

        Map<LocalDate, Long> danmakuMap = TimeUtils.toDailyCountMap(
                statsMapper.selectDailyDanmakuCounts(rangeStart, rangeEnd));
        Map<LocalDate, Long> reviewMap = TimeUtils.toDailyCountMap(
                statsMapper.selectDailyReviewCounts(rangeStart, rangeEnd));
        Map<LocalDate, Long> commentMap = TimeUtils.toDailyCountMap(
                statsMapper.selectDailyCommentCounts(rangeStart, rangeEnd));

        List<InteractionDailyTrendVO> dailyTrends = dates.stream()
                .map(date -> new InteractionDailyTrendVO(
                        date,
                        danmakuMap.getOrDefault(date, 0L),
                        reviewMap.getOrDefault(date, 0L),
                        commentMap.getOrDefault(date, 0L)))
                .toList();

        return new InteractionStatsVO(
                safeSummary.totalFavorites(),
                safeSummary.normalDanmakus(),
                safeSummary.hiddenDanmakus(),
                safeSummary.normalReviews(),
                safeSummary.blockedReviews(),
                safeSummary.normalComments(),
                safeSummary.blockedComments(),
                days,
                dailyTrends);
    }
}
