package com.nep.yozora.anime.episode.mapper;

import java.time.OffsetDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.nep.yozora.anime.episode.model.entity.EpisodeVideo;

/**
 * 分集视频版本表数据访问接口
 */
@Mapper
public interface EpisodeVideoMapper extends BaseMapper<EpisodeVideo> {

    /**
     * 原子锁定超过冷却期或失败保留期的未删除视频记录并返回本次实际锁定的主键、原片与产物前缀
     *
     * @param replaceDeadline 冷却期淘汰截止时间 (UTC)
     * @param failedDeadline  失败记录保留截止时间 (UTC)
     * @param now             当前基准时间 (UTC)
     * @param limit           单批最大锁定条数
     * @return 本次实际完成逻辑锁定的分集视频列表
     */
    List<EpisodeVideo> lockExpiredVideosForCleanup(
            @Param("replaceDeadline") OffsetDateTime replaceDeadline,
            @Param("failedDeadline") OffsetDateTime failedDeadline,
            @Param("now") OffsetDateTime now,
            @Param("limit") int limit);
}
