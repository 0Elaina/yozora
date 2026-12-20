package com.nep.yozora.interaction.stats.mapper;

import java.time.OffsetDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.nep.yozora.interaction.stats.model.dto.AnimeCountDelta;
import com.nep.yozora.interaction.stats.model.dto.AnimeRatingDelta;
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

    /**
     * 批量原子递增番剧评分人数与评分总和（按 animeId 升序聚合写入，不存在时自动初始化）
     *
     * @param deltas 番剧评分增量列表，须非空
     * @param now    当前 UTC 时间
     * @return 受影响行数
     */
    int batchIncrementRatingStats(
            @Param("deltas") List<AnimeRatingDelta> deltas,
            @Param("now") OffsetDateTime now);

    /**
     * 批量原子递减番剧评分人数与评分总和（按 animeId 升序加行锁，下限保护为 0）
     *
     * @param deltas 番剧评分减量列表，须非空
     * @param now    当前 UTC 时间
     * @return 受影响行数
     */
    int batchDecrementRatingStats(
            @Param("deltas") List<AnimeRatingDelta> deltas,
            @Param("now") OffsetDateTime now);

    /**
     * 原子递增指定番剧的评分统计（复用批量实现）
     *
     * @param animeId 番剧 ID
     * @param score   新增分值
     * @param now     当前 UTC 时间
     * @return 受影响行数
     */
    default int incrementRatingStats(Long animeId, int score, OffsetDateTime now) {
        return batchIncrementRatingStats(List.of(new AnimeRatingDelta(animeId, 1, score)), now);
    }

    /**
     * 原子递减指定番剧的评分统计（复用批量实现）
     *
     * @param animeId 番剧 ID
     * @param score   移除分值
     * @param now     当前 UTC 时间
     * @return 受影响行数
     */
    default int decrementRatingStats(Long animeId, int score, OffsetDateTime now) {
        return batchDecrementRatingStats(List.of(new AnimeRatingDelta(animeId, 1, score)), now);
    }

    /**
     * 原子调整指定番剧的评分总和（用于用户修改已有评分时按差值更新，不改变评分人数）
     *
     * @param animeId    番剧 ID
     * @param scoreDelta 新旧分值差（可正可负）
     * @param now        当前 UTC 时间
     * @return 受影响行数
     */
    int adjustRatingScoreSum(
            @Param("animeId") Long animeId,
            @Param("scoreDelta") int scoreDelta,
            @Param("now") OffsetDateTime now);

    /**
     * 批量原子递增番剧可见主楼评论总数（按 animeId 升序聚合写入，不存在时自动初始化）
     *
     * @param deltas 番剧主楼评论增量列表，须非空
     * @param now    当前 UTC 时间
     * @return 受影响行数
     */
    int batchIncrementCommentCount(
            @Param("deltas") List<AnimeCountDelta> deltas,
            @Param("now") OffsetDateTime now);

    /**
     * 批量原子递减番剧可见主楼评论总数（按 animeId 升序加行锁，下限保护为 0）
     *
     * @param deltas 番剧主楼评论减量列表，须非空
     * @param now    当前 UTC 时间
     * @return 受影响行数
     */
    int batchDecrementCommentCount(
            @Param("deltas") List<AnimeCountDelta> deltas,
            @Param("now") OffsetDateTime now);

    /**
     * 原子递增指定番剧的可见主楼评论总数（复用批量实现）
     *
     * @param animeId 番剧 ID
     * @param delta   递增数量，须大于 0
     * @param now     当前 UTC 时间
     * @return 受影响行数
     */
    default int incrementCommentCount(Long animeId, int delta, OffsetDateTime now) {
        return batchIncrementCommentCount(List.of(new AnimeCountDelta(animeId, delta)), now);
    }

    /**
     * 原子递减指定番剧的可见主楼评论总数（复用批量实现）
     *
     * @param animeId 番剧 ID
     * @param delta   递减数量，须大于 0
     * @param now     当前 UTC 时间
     * @return 受影响行数
     */
    default int decrementCommentCount(Long animeId, int delta, OffsetDateTime now) {
        return batchDecrementCommentCount(List.of(new AnimeCountDelta(animeId, delta)), now);
    }
}
