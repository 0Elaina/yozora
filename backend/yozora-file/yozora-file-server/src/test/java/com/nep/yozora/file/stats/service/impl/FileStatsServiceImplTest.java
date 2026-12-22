package com.nep.yozora.file.stats.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.nep.yozora.file.stats.mapper.FileStatsMapper;
import com.nep.yozora.file.stats.model.dto.FileAssetStatsSummary;
import com.nep.yozora.file.stats.model.dto.FileJobStatsSummary;
import com.nep.yozora.file.stats.model.vo.FileStatsVO;

@ExtendWith(MockitoExtension.class)
class FileStatsServiceImplTest {

    @Mock
    private FileStatsMapper fileStatsMapper;

    private FileStatsServiceImpl fileStatsService;

    @BeforeEach
    void setUp() {
        fileStatsService = new FileStatsServiceImpl(fileStatsMapper);
    }

    @Test
    void combinesAvailableFileAndJobStats() {
        when(fileStatsMapper.selectAvailableFileStats())
                .thenReturn(new FileAssetStatsSummary(50L, 42L, 35L, 15L, 102400L, 90000L));
        when(fileStatsMapper.selectJobStats())
                .thenReturn(new FileJobStatsSummary(2L, 1L, 30L, 3L));

        FileStatsVO stats = fileStatsService.getFileStats();

        assertThat(stats.availableFiles()).isEqualTo(50L);
        assertThat(stats.boundFiles()).isEqualTo(42L);
        assertThat(stats.imageFiles()).isEqualTo(35L);
        assertThat(stats.videoFiles()).isEqualTo(15L);
        assertThat(stats.totalAvailableBytes()).isEqualTo(102400L);
        assertThat(stats.totalBoundBytes()).isEqualTo(90000L);
        assertThat(stats.pendingJobs()).isEqualTo(2L);
        assertThat(stats.processingJobs()).isEqualTo(1L);
        assertThat(stats.succeededJobs()).isEqualTo(30L);
        assertThat(stats.failedJobs()).isEqualTo(3L);
    }
}
