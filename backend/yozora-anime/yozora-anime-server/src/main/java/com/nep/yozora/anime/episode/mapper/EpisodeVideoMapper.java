package com.nep.yozora.anime.episode.mapper;

import java.time.OffsetDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.nep.yozora.anime.episode.mapper.model.EpisodeVideoFailUpdate;
import com.nep.yozora.anime.episode.model.entity.EpisodeVideo;

/**
 * 分集视频版本表数据访问接口
 */
@Mapper
public interface EpisodeVideoMapper extends BaseMapper<EpisodeVideo> {

    /**
     * 批量将非就绪且未删除的分集视频标记为失败状态
     *
     * @param items     失败更新项列表
     * @param updatedAt 更新时间
     * @return 实际更新行数
     */
    int batchMarkFailed(
            @Param("items") List<EpisodeVideoFailUpdate> items,
            @Param("updatedAt") OffsetDateTime updatedAt);
}
