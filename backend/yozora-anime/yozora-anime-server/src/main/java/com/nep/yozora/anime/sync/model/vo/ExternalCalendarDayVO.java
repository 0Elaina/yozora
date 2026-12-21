package com.nep.yozora.anime.sync.model.vo;

import java.time.DayOfWeek;
import java.util.List;

/**
 * 外部源单日放送表预览视图
 */
public record ExternalCalendarDayVO(
        DayOfWeek weekday,
        List<ExternalAnimeCandidateVO> items) {
}
