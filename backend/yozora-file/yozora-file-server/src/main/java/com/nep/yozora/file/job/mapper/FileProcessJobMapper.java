package com.nep.yozora.file.job.mapper;

import org.apache.ibatis.annotations.Mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.nep.yozora.file.job.model.entity.FileProcessJob;

/**
 * 文件异步处理任务持久层接口
 */
@Mapper
public interface FileProcessJobMapper extends BaseMapper<FileProcessJob> {

}
