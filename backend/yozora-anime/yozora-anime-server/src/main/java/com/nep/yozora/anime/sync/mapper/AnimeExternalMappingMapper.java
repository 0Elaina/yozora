package com.nep.yozora.anime.sync.mapper;

import org.apache.ibatis.annotations.Mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.nep.yozora.anime.sync.model.entity.AnimeExternalMapping;

@Mapper
public interface AnimeExternalMappingMapper extends BaseMapper<AnimeExternalMapping> {
}
