package com.nep.yozora.anime.tag.mapper;

import java.util.Collection;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.nep.yozora.anime.tag.model.entity.Tag;

@Mapper
public interface TagMapper extends BaseMapper<Tag> {

    /**
     * 按小写名称集合查询库中已存在的标签小写名称
     *
     * @param lowerNames 非空小写标签名集合
     * @return 已存在的小写标签名列表
     */
    List<String> selectExistingLowerNames(@Param("lowerNames") Collection<String> lowerNames);
}
