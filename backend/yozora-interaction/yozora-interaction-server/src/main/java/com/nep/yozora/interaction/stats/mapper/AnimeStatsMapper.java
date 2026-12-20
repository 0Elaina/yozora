package com.nep.yozora.interaction.stats.mapper;

import java.time.OffsetDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.nep.yozora.interaction.stats.model.dto.AnimeCountDelta;
import com.nep.yozora.interaction.stats.model.entity.AnimeStats;

@Mapper
public interface AnimeStatsMapper extends BaseMapper<AnimeStats> {

    /**
     * 原子递增指定番剧的收藏人数，不存在统计记录时自动初始化为 1
     *
     * @param animeId 番剧 ID
     * @param now     当前 UTC 时间
     * @return 受影响行数
     */
    int incrementFavoriteCount(@Param("animeId") Long animeId, @Param("now") OffsetDateTime now);

    /**
     * 原子递减指定番剧的收藏人数（下限保护为 0）
     *
     * @param animeId 番剧 ID
     * @param now     当前 UTC 时间
     * @return 受影响行数
     */
    int decrementFavoriteCount(@Param("animeId") Long animeId, @Param("now") OffsetDateTime now);

    /**
     * 批量原子递增番剧可见弹幕总数（按 animeId 升序加锁，不存在统计记录时自动初始化）
     *
     * @param deltas 番剧弹幕增量列表，须非空
     * @param now    当前 UTC 时间
     * @return 受影响行数
     */
    int batchIncrementDanmakuCount(
            @Param("deltas") List<AnimeCountDelta> deltas,
            @Param("now") OffsetDateTime now);

    /**
     * 批量原子递减番剧可见弹幕总数（按 animeId 升序加锁，下限保护为 0）
     *
     * @param deltas 番剧弹幕减量列表，须非空
     * @param now    当前 UTC 时间
     * @return 受影响行数
     */
    int batchDecrementDanmakuCount(
            @Param("deltas") List<AnimeCountDelta> deltas,
            @Param("now") OffsetDateTime now);

    /**
     * 原子递增指定番剧的可见弹幕总数（复用批量实现）
     *
     * @param animeId 番剧 ID
     * @param delta   递增数量，须大于 0
     * @param now     当前 UTC 时间
     * @return 受影响行数
     */
    default int incrementDanmakuCount(Long animeId, int delta, OffsetDateTime now) {
        return batchIncrementDanmakuCount(List.of(new AnimeCountDelta(animeId, delta)), now);
    }

    /**
     * 原子递减指定番剧的可见弹幕总数（复用批量实现）
     *
     * @param animeId 番剧 ID
     * @param delta   递减数量，须大于 0
     * @param now     当前 UTC 时间
     * @return 受影响行数
     */
    default int decrementDanmakuCount(Long animeId, int delta, OffsetDateTime now) {
        return batchDecrementDanmakuCount(List.of(new AnimeCountDelta(animeId, delta)), now);
    }
}
