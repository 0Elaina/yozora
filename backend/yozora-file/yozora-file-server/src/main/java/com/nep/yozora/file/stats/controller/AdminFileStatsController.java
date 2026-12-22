package com.nep.yozora.file.stats.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.file.stats.model.vo.FileStatsVO;
import com.nep.yozora.file.stats.service.FileStatsService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * 管理端文件资产与转码任务统计控制器
 */
@Tag(name = "文件管理接口")
@RestController
@RequestMapping("/api/v1/admin/files/stats")
@RequiredArgsConstructor
public class AdminFileStatsController {

    private final FileStatsService fileStatsService;

    @Operation(summary = "查询文件资产与异步任务概览统计")
    @GetMapping
    public ApiResponse<FileStatsVO> getFileStats() {
        AuthContext.requireAdmin();
        return ApiResponse.success(fileStatsService.getFileStats());
    }
}
