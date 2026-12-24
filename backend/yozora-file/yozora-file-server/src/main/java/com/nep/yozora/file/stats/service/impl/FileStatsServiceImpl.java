package com.nep.yozora.file.stats.service.impl;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nep.yozora.file.stats.mapper.FileStatsMapper;
import com.nep.yozora.file.stats.model.dto.FileAssetStatsSummary;
import com.nep.yozora.file.stats.model.vo.FileStatsVO;
import com.nep.yozora.file.stats.service.FileStatsService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class FileStatsServiceImpl implements FileStatsService {

    private final FileStatsMapper fileStatsMapper;

    @Override
    @Transactional(readOnly = true)
    public FileStatsVO getFileStats() {
        FileAssetStatsSummary files = fileStatsMapper.selectAvailableFileStats();
        FileAssetStatsSummary safeFiles = files != null ? files : FileAssetStatsSummary.empty();

        return new FileStatsVO(
                safeFiles.availableFiles(),
                safeFiles.boundFiles(),
                safeFiles.imageFiles(),
                safeFiles.videoFiles(),
                safeFiles.totalAvailableBytes(),
                safeFiles.totalBoundBytes());
    }
}
