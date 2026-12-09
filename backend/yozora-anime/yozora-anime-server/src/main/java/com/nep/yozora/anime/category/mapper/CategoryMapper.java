package com.nep.yozora.anime.category.mapper;

import org.apache.ibatis.annotations.Mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.nep.yozora.anime.category.model.entity.Category;

@Mapper
public interface CategoryMapper extends BaseMapper<Category> {
}
