package com.nep.yozora.interaction.review.mapper;

import java.time.OffsetDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.nep.yozora.interaction.review.model.dto.ReviewAnimeDelta;
import com.nep.yozora.interaction.review.model.entity.AnimeReview;
import com.nep.yozora.interaction.review.model.enums.ReviewStatus;

@Mapper
public interface AnimeReviewMapper extends BaseMapper<AnimeReview> {

    /**
     * 按主键查询并锁定指定评价记录（防止并发改分导致删除扣减旧分值）
     *
     * @param reviewId 评价 ID
     * @return 评价实体，不存在时为 null
     */
    AnimeReview selectByIdForUpdate(@Param("reviewId") Long reviewId);

    /**
     * 查询并锁定用户对指定番剧的未逻辑删除评价记录
     *
     * @param userId  用户 ID
     * @param animeId 番剧 ID
     * @return 未删除评价实体，不存在时为 null
     */
    AnimeReview selectActiveForUpdate(@Param("userId") Long userId, @Param("animeId") Long animeId);

    /**
     * 原子递增指定评价的点赞总数（不修改 updated_at）
     *
     * @param reviewId 评价 ID
     * @return 受影响行数
     */
    int incrementLikeCount(@Param("reviewId") Long reviewId);

    /**
     * 原子递减指定评价的点赞总数并做非负兜底（不修改 updated_at）
     *
     * @param reviewId 评价 ID
     * @return 受影响行数
     */
    int decrementLikeCount(@Param("reviewId") Long reviewId);

    /**
     * 按主键升序加锁批量切换未删除评价状态，并按番剧分组返回实际翻转条数与评分总和
     *
     * @param ids          评价 ID 列表
     * @param targetStatus 目标状态（NORMAL 或 BLOCKED）
     * @param now          当前 UTC 时间
     * @return 按 animeId 升序排列的受影响统计列表
     */
    List<ReviewAnimeDelta> updateStatusReturningDeltas(
            @Param("ids") List<Long> ids,
            @Param("targetStatus") ReviewStatus targetStatus,
            @Param("now") OffsetDateTime now);

    /**
     * 按主键升序加锁批量逻辑删除未删除评价，并按番剧分组返回总删除数与原 NORMAL 的计数及分值和
     *
     * @param ids 评价 ID 列表
     * @param now 当前 UTC 时间
     * @return 按 animeId 升序排列的受影响统计列表
     */
    List<ReviewAnimeDelta> softDeleteReturningDeltas(
            @Param("ids") List<Long> ids,
            @Param("now") OffsetDateTime now);
}
