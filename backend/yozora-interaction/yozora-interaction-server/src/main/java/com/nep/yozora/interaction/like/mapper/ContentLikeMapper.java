package com.nep.yozora.interaction.like.mapper;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.nep.yozora.interaction.like.model.enums.LikeTargetType;

@Mapper
public interface ContentLikeMapper {

    /**
     * 幂等写入点赞记录（主键冲突时静默跳过并返回 0）
     *
     * @param userId     用户 ID
     * @param targetType 点赞目标类型
     * @param targetId   点赞目标 ID
     * @param now        当前 UTC 时间
     * @return 实际写入行数（0 或 1）
     */
    int insertIgnore(
            @Param("userId") Long userId,
            @Param("targetType") LikeTargetType targetType,
            @Param("targetId") Long targetId,
            @Param("now") OffsetDateTime now);

    /**
     * 幂等删除点赞记录
     *
     * @param userId     用户 ID
     * @param targetType 点赞目标类型
     * @param targetId   点赞目标 ID
     * @return 实际删除行数（0 或 1）
     */
    int deleteLike(
            @Param("userId") Long userId,
            @Param("targetType") LikeTargetType targetType,
            @Param("targetId") Long targetId);

    /**
     * 批量查询指定用户在目标集合中已点赞的目标 ID 列表
     *
     * @param userId     用户 ID
     * @param targetType 点赞目标类型
     * @param targetIds  待核验的目标 ID 集合，须非空
     * @return 已点赞的目标 ID 列表
     */
    List<Long> selectLikedTargetIds(
            @Param("userId") Long userId,
            @Param("targetType") LikeTargetType targetType,
            @Param("targetIds") Collection<Long> targetIds);
}
