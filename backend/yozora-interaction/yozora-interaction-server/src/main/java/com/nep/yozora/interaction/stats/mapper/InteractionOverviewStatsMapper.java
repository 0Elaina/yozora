package com.nep.yozora.interaction.stats.mapper;

import java.time.OffsetDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.nep.yozora.common.core.response.DailyCountItem;
import com.nep.yozora.interaction.stats.model.dto.InteractionStatsSummary;

@Mapper
public interface InteractionOverviewStatsMapper {

    InteractionStatsSummary selectSummary();

    List<DailyCountItem> selectDailyDanmakuCounts(
            @Param("rangeStart") OffsetDateTime rangeStart,
            @Param("rangeEnd") OffsetDateTime rangeEnd);

    List<DailyCountItem> selectDailyReviewCounts(
            @Param("rangeStart") OffsetDateTime rangeStart,
            @Param("rangeEnd") OffsetDateTime rangeEnd);

    List<DailyCountItem> selectDailyCommentCounts(
            @Param("rangeStart") OffsetDateTime rangeStart,
            @Param("rangeEnd") OffsetDateTime rangeEnd);
}
