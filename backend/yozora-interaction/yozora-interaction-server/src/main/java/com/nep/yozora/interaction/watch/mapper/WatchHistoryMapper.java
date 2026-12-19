package com.nep.yozora.interaction.watch.mapper;

import java.time.OffsetDateTime;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.nep.yozora.interaction.watch.model.entity.WatchHistory;

@Mapper
public interface WatchHistoryMapper extends BaseMapper<WatchHistory> {

    /**
     * 原子写入或更新番剧维度最近观看历史快照
     *
     * @param userId          用户 ID
     * @param animeId         番剧 ID
     * @param episodeId       最近观看分集 ID
     * @param progressSeconds 播放进度 (秒)
     * @param durationSeconds 视频总时长快照 (秒)
     * @param completed       该分集最终完播状态
     * @param watchedAt       观看时间 (UTC)
     * @return 受影响行数
     */
    int upsert(
            @Param("userId") Long userId,
            @Param("animeId") Long animeId,
            @Param("episodeId") Long episodeId,
            @Param("progressSeconds") int progressSeconds,
            @Param("durationSeconds") int durationSeconds,
            @Param("completed") boolean completed,
            @Param("watchedAt") OffsetDateTime watchedAt);
}
