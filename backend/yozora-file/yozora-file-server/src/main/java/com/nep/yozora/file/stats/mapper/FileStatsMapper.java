package com.nep.yozora.file.stats.mapper;

import org.apache.ibatis.annotations.Mapper;

import com.nep.yozora.file.stats.model.dto.FileAssetStatsSummary;
import com.nep.yozora.file.stats.model.dto.FileJobStatsSummary;

@Mapper
public interface FileStatsMapper {

    FileAssetStatsSummary selectAvailableFileStats();

    FileJobStatsSummary selectJobStats();
}
