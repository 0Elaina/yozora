package com.nep.yozora.anime.episode.mapper;

import org.apache.ibatis.annotations.Mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.nep.yozora.anime.episode.model.entity.EpisodeVideo;

/**
 * 分集视频版本表数据访问接口
 */
@Mapper
public interface EpisodeVideoMapper extends BaseMapper<EpisodeVideo> {
}
