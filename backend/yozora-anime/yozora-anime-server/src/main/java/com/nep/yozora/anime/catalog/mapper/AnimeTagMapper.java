package com.nep.yozora.anime.catalog.mapper;

import org.apache.ibatis.annotations.Mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.nep.yozora.anime.catalog.model.entity.AnimeTag;

@Mapper
public interface AnimeTagMapper extends BaseMapper<AnimeTag> {
}
