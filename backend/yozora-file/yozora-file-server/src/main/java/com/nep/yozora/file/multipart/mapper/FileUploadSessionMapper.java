package com.nep.yozora.file.multipart.mapper;

import org.apache.ibatis.annotations.Mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.nep.yozora.file.multipart.model.entity.FileUploadSession;

@Mapper
public interface FileUploadSessionMapper extends BaseMapper<FileUploadSession> {

}
