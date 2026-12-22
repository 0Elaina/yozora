package com.nep.yozora.file.stats.service;

import com.nep.yozora.file.stats.model.vo.FileStatsVO;

/**
 * 管理端文件资产与异步任务概览统计服务
 */
public interface FileStatsService {

    FileStatsVO getFileStats();
}
