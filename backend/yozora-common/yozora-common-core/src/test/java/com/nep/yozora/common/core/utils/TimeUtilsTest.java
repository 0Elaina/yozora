package com.nep.yozora.common.core.utils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.nep.yozora.common.core.response.DailyCountItem;

class TimeUtilsTest {

    @Test
    void buildsAscendingDateWindowAndFillsMissingDaysWithZero() {
        LocalDate end = LocalDate.of(2026, 12, 22);
        List<LocalDate> dates = TimeUtils.recentUtcDates(end, 3);

        assertThat(dates).containsExactly(
                LocalDate.of(2026, 12, 20),
                LocalDate.of(2026, 12, 21),
                LocalDate.of(2026, 12, 22));
        assertThat(TimeUtils.startOfUtcDay(dates.getFirst()))
                .isEqualTo(OffsetDateTime.of(2026, 12, 20, 0, 0, 0, 0, ZoneOffset.UTC));

        List<DailyCountItem> filled = TimeUtils.fillDailyCounts(dates, List.of(
                new DailyCountItem(LocalDate.of(2026, 12, 20), 4L),
                new DailyCountItem(LocalDate.of(2026, 12, 22), 9L)));

        assertThat(filled).containsExactly(
                new DailyCountItem(LocalDate.of(2026, 12, 20), 4L),
                new DailyCountItem(LocalDate.of(2026, 12, 21), 0L),
                new DailyCountItem(LocalDate.of(2026, 12, 22), 9L));
    }

    @Test
    void rejectsNonPositiveDays() {
        assertThatThrownBy(() -> TimeUtils.recentUtcDates(LocalDate.of(2026, 12, 22), 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
