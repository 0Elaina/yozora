package com.nep.yozora.file.job.controller;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.file.job.model.dto.FileJobQuery;
import com.nep.yozora.file.job.model.vo.FileJobDetailVO;
import com.nep.yozora.file.job.model.vo.FileJobVO;
import com.nep.yozora.file.job.service.FileJobCommandService;
import com.nep.yozora.file.job.service.FileJobQueryService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

/**
 * 管理端文件处理任务控制器
 * 提供文件异步处理任务的分页查询、详情查看与失败手动重试接口
 */
@Tag(name = "文件处理任务管理接口")
@RestController
@RequestMapping("/api/v1/admin/files/jobs")
@RequiredArgsConstructor
public class AdminFileJobController {
    private final FileJobQueryService fileJobQueryService;
    private final FileJobCommandService fileJobCommandService;

    /**
     * 分页查询文件处理任务列表
     *
     * @param query 分页与筛选参数
     * @return 任务分页列表响应
     */
    @Operation(summary = "分页查询文件处理任务列表")
    @GetMapping
    public ApiResponse<PageResult<FileJobVO>> pageJobs(@Valid @ParameterObject @ModelAttribute FileJobQuery query) {
        AuthContext.requireAdmin();
        return ApiResponse.success(fileJobQueryService.pageJobs(query));
    }

    /**
     * 查询文件处理任务完整详情
     *
     * @param jobId 任务 ID
     * @return 任务详情响应
     */
    @Operation(summary = "查询文件处理任务详情")
    @GetMapping("/{jobId}")
    public ApiResponse<FileJobDetailVO> getJob(@PathVariable @Positive(message = "任务 ID 必须大于 0") Long jobId) {
        AuthContext.requireAdmin();
        return ApiResponse.success(fileJobQueryService.getJobDetail(jobId));
    }

    /**
     * 手动重试失败状态的文件处理任务
     *
     * @param jobId 任务 ID
     * @return 空响应
     */
    @Operation(summary = "手动重试失败的文件处理任务")
    @PostMapping("/{jobId}/retry")
    public ApiResponse<Void> retryJob(@PathVariable @Positive(message = "任务 ID 必须大于 0") Long jobId) {
        AuthContext.requireAdmin();
        fileJobCommandService.retryJob(jobId);
        return ApiResponse.success();
    }
}
