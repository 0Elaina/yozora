package com.nep.yozora.anime.catalog.mapper;

import org.apache.ibatis.annotations.Mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.nep.yozora.anime.catalog.model.entity.Anime;

@Mapper
public interface AnimeMapper extends BaseMapper<Anime> {
}
