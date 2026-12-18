package com.nep.yozora.file.job.controller;

import java.util.List;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.file.api.model.dto.CreateFileJobRequest;
import com.nep.yozora.file.api.model.dto.FileJobBatchDeleteRequest;
import com.nep.yozora.file.api.model.dto.FileJobBatchQueryRequest;
import com.nep.yozora.file.api.model.dto.FileJobDTO;
import com.nep.yozora.file.job.service.FileJobCommandService;
import com.nep.yozora.file.job.service.FileJobQueryService;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

/**
 * 内部文件处理任务控制器
 * 提供跨服务任务创建、查询与逻辑删除接口
 */
@Hidden
@RestController
@RequestMapping("/internal/v1/files/jobs")
@RequiredArgsConstructor
public class InternalFileJobController {
    private final FileJobCommandService fileJobCommandService;
    private final FileJobQueryService fileJobQueryService;

    /**
     * 内部创建文件处理任务并原子认领源文件
     *
     * @param request 创建任务请求参数
     * @return 文件处理任务传输对象响应
     */
    @PostMapping
    public ApiResponse<FileJobDTO> createJob(@Valid @RequestBody CreateFileJobRequest request) {
        return ApiResponse.success(fileJobCommandService.createJob(request));
    }

    /**
     * 内部查询单个文件处理任务详情
     *
     * @param jobId 任务 ID
     * @return 文件处理任务传输对象响应
     */
    @GetMapping("/{jobId}")
    public ApiResponse<FileJobDTO> getJob(@PathVariable @Positive(message = "任务 ID 必须大于 0") Long jobId) {
        return ApiResponse.success(fileJobQueryService.getJob(jobId));
    }

    /**
     * 内部批量查询未删除的文件处理任务
     *
     * @param request 批量查询请求参数
     * @return 文件处理任务列表响应
     */
    @PostMapping("/batch-query")
    public ApiResponse<List<FileJobDTO>> batchGetJobs(@Valid @RequestBody FileJobBatchQueryRequest request) {
        return ApiResponse.success(fileJobQueryService.batchGetJobs(request.jobIds()));
    }

    /**
     * 重试文件处理任务
     *
     * @param jobId 任务 ID
     * @return 空响应结果
     */
    @PostMapping("/{jobId}/retry")
    public ApiResponse<Void> retryJob(@PathVariable @Positive(message = "任务 ID 必须大于 0") Long jobId) {
        fileJobCommandService.retryJob(jobId);
        return ApiResponse.success();
    }

    /**
     * 内部逻辑删除单个文件处理任务产物
     *
     * @param jobId 任务 ID
     * @return 空响应
     */
    @DeleteMapping("/{jobId}")
    public ApiResponse<Void> deleteJob(@PathVariable @Positive(message = "任务 ID 必须大于 0") Long jobId) {
        fileJobCommandService.deleteJob(jobId);
        return ApiResponse.success();
    }

    /**
     * 内部批量逻辑删除文件处理任务产物
     *
     * @param request 批量删除请求参数
     * @return 空响应
     */
    @PostMapping("/batch-delete")
    public ApiResponse<Void> batchDeleteJobs(@Valid @RequestBody FileJobBatchDeleteRequest request) {
        fileJobCommandService.batchDeleteJobs(request.jobIds());
        return ApiResponse.success();
    }
}
