package com.nep.yozora.file.mapper;

import org.apache.ibatis.annotations.Mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.nep.yozora.file.model.entity.FileObject;

@Mapper
public interface FileObjectMapper extends BaseMapper<FileObject> {

}
