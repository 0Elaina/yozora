package com.nep.yozora.interaction.comment.mapper;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.nep.yozora.interaction.comment.model.dto.CommentCountDelta;
import com.nep.yozora.interaction.comment.model.dto.CommentMutationDelta;
import com.nep.yozora.interaction.comment.model.entity.Comment;
import com.nep.yozora.interaction.comment.model.enums.CommentStatus;

@Mapper
public interface CommentMapper extends BaseMapper<Comment> {

    /**
     * 按主键升序查询并锁定指定评论集合（统一锁序防死锁）
     *
     * @param ids 评论 ID 集合，须非空
     * @return 锁定后的评论列表
     */
    List<Comment> selectByIdsForUpdate(@Param("ids") Collection<Long> ids);

    /**
     * 按主键升序锁定目标评论集合所涉及的全部主楼评论（独立语句执行，确保后续查询看到最新子回复并统一主楼优先锁序）
     *
     * @param ids 评论 ID 集合，须非空
     * @return 已锁定的主楼评论 ID 列表
     */
    List<Long> lockInvolvedRootsForUpdate(@Param("ids") Collection<Long> ids);

    /**
     * 通过窗口函数一次性查询一批主楼各自最早的 N 条正常子回复
     *
     * @param rootIds      主楼评论 ID 集合，须非空
     * @param limitPerRoot 每条主楼最多返回的子回复条数
     * @return 按主楼与创建时间正序排列的预览子回复列表
     */
    List<Comment> selectPreviewRepliesByRootIds(
            @Param("rootIds") Collection<Long> rootIds,
            @Param("limitPerRoot") int limitPerRoot);

    /**
     * 批量原子递增主楼的正常子回复数（按主键升序加锁，不修改 updated_at）
     *
     * @param deltas 主楼回复数增量列表，须非空
     * @return 受影响行数
     */
    int batchIncrementReplyCount(@Param("deltas") List<CommentCountDelta> deltas);

    /**
     * 批量原子递减主楼的正常子回复数（按主键升序加锁，下限保护为 0，不修改 updated_at）
     *
     * @param deltas 主楼回复数减量列表，须非空
     * @return 受影响行数
     */
    int batchDecrementReplyCount(@Param("deltas") List<CommentCountDelta> deltas);

    /**
     * 原子递增单条主楼的正常子回复数（复用批量实现）
     *
     * @param rootId 主楼评论 ID
     * @param delta  递增数量
     * @return 受影响行数
     */
    default int incrementReplyCount(Long rootId, int delta) {
        return batchIncrementReplyCount(List.of(new CommentCountDelta(rootId, delta)));
    }

    /**
     * 原子递减单条主楼的正常子回复数（复用批量实现）
     *
     * @param rootId 主楼评论 ID
     * @param delta  递减数量
     * @return 受影响行数
     */
    default int decrementReplyCount(Long rootId, int delta) {
        return batchDecrementReplyCount(List.of(new CommentCountDelta(rootId, delta)));
    }

    /**
     * 原子递增指定评论的点赞总数（不修改 updated_at）
     *
     * @param commentId 评论 ID
     * @return 受影响行数
     */
    int incrementLikeCount(@Param("commentId") Long commentId);

    /**
     * 原子递减指定评论的点赞总数并做非负兜底（不修改 updated_at）
     *
     * @param commentId 评论 ID
     * @return 受影响行数
     */
    int decrementLikeCount(@Param("commentId") Long commentId);

    /**
     * 按主键升序加锁批量切换未删除评论的治理状态，返回按番剧/主楼分组的实际翻转统计
     *
     * @param ids          评论 ID 列表
     * @param targetStatus 目标状态（NORMAL 或 BLOCKED）
     * @param now          当前 UTC 时间
     * @return 受影响统计列表
     */
    List<CommentMutationDelta> updateStatusReturningDeltas(
            @Param("ids") List<Long> ids,
            @Param("targetStatus") CommentStatus targetStatus,
            @Param("now") OffsetDateTime now);

    /**
     * 按主键升序加锁批量逻辑删除未删除评论（删主楼时自动级联删除其下未删子回复）
     *
     * @param ids 评论 ID 列表
     * @param now 当前 UTC 时间
     * @return 受影响统计列表（已被级联删除的主楼其子回复不再返回有效主楼扣减项）
     */
    List<CommentMutationDelta> softDeleteReturningDeltas(
            @Param("ids") List<Long> ids,
            @Param("now") OffsetDateTime now);
}
