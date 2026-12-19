package com.nep.yozora.interaction.watch.mapper;

import java.time.OffsetDateTime;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.nep.yozora.interaction.watch.model.entity.EpisodeProgress;

@Mapper
public interface EpisodeProgressMapper extends BaseMapper<EpisodeProgress> {

    /**
     * 原子写入或更新分集播放进度并粘性保留已看完状态，返回落库后的最终完播标记
     *
     * @param userId          用户 ID
     * @param episodeId       分集 ID
     * @param animeId         所属番剧 ID
     * @param progressSeconds 播放进度 (秒)
     * @param durationSeconds 视频总时长快照 (秒)
     * @param completed       本次上报是否达到完播阈值
     * @param watchedAt       观看时间 (UTC)
     * @return 落库后的最终完播状态；若库中已有更新的记录导致本次跳过更新则返回 null
     */
    Boolean upsert(
            @Param("userId") Long userId,
            @Param("episodeId") Long episodeId,
            @Param("animeId") Long animeId,
            @Param("progressSeconds") int progressSeconds,
            @Param("durationSeconds") int durationSeconds,
            @Param("completed") boolean completed,
            @Param("watchedAt") OffsetDateTime watchedAt);
}
