package com.nep.yozora.anime.sync.mapper;

import org.apache.ibatis.annotations.Mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.nep.yozora.anime.sync.model.entity.EpisodeExternalMapping;

@Mapper
public interface EpisodeExternalMappingMapper extends BaseMapper<EpisodeExternalMapping> {
}
