package com.nep.yozora.interaction.danmaku.mapper;

import java.time.OffsetDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.nep.yozora.interaction.danmaku.model.dto.DanmakuAnimeDelta;
import com.nep.yozora.interaction.danmaku.model.entity.Danmaku;
import com.nep.yozora.interaction.danmaku.model.enums.DanmakuStatus;

@Mapper
public interface DanmakuMapper extends BaseMapper<Danmaku> {

    /**
     * 拉取指定分集最新 N 条正常弹幕，并按时间轴正序返回
     *
     * @param episodeId 分集 ID
     * @param limit     最大返回条数
     * @return 按 timeMs、id 升序排列的正常弹幕列表
     */
    List<Danmaku> selectLatestNormalByEpisode(@Param("episodeId") Long episodeId, @Param("limit") int limit);

    /**
     * 条件批量切换未逻辑删除弹幕的治理状态，并按番剧分组返回实际状态翻转行数
     *
     * @param ids          弹幕 ID 列表
     * @param targetStatus 目标状态（NORMAL 或 HIDDEN）
     * @param now          当前 UTC 时间
     * @return 按 animeId 升序排列的受影响统计列表
     */
    List<DanmakuAnimeDelta> updateStatusReturningDeltas(
            @Param("ids") List<Long> ids,
            @Param("targetStatus") DanmakuStatus targetStatus,
            @Param("now") OffsetDateTime now);

    /**
     * 条件批量逻辑删除未删除弹幕，并按番剧分组返回总删除数与删前为 NORMAL 的数量
     *
     * @param ids 弹幕 ID 列表
     * @param now 当前 UTC 时间
     * @return 按 animeId 升序排列的受影响统计列表
     */
    List<DanmakuAnimeDelta> softDeleteReturningDeltas(
            @Param("ids") List<Long> ids,
            @Param("now") OffsetDateTime now);
}
