package com.nep.yozora.file.api.client;

import java.util.List;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.file.api.model.dto.CreateFileJobRequest;
import com.nep.yozora.file.api.model.dto.FileJobBatchDeleteRequest;
import com.nep.yozora.file.api.model.dto.FileJobBatchQueryRequest;
import com.nep.yozora.file.api.model.dto.FileJobDTO;

import jakarta.validation.Valid;

@FeignClient(name = "yozora-file", contextId = "fileJobInternalClient", path = "/internal/v1/files/jobs")
public interface FileJobInternalClient {

    /**
     * 创建文件处理任务并原子认领源文件
     *
     * @param request 创建任务请求参数
     * @return 文件处理任务视图
     */
    @PostMapping
    ApiResponse<FileJobDTO> createJob(@Valid @RequestBody CreateFileJobRequest request);

    /**
     * 根据任务 ID 查询文件处理任务详情
     *
     * @param jobId 任务 ID
     * @return 文件处理任务视图
     */
    @GetMapping("/{jobId}")
    ApiResponse<FileJobDTO> getJob(@PathVariable Long jobId);

    /**
     * 按任务 ID 列表批量查询未删除的文件处理任务
     *
     * @param request 批量查询任务请求参数
     * @return 文件处理任务列表响应
     */
    @PostMapping("/batch-query")
    ApiResponse<List<FileJobDTO>> batchGetJobs(@Valid @RequestBody FileJobBatchQueryRequest request);

    /**
     * 重试文件处理任务
     *
     * @param jobId 任务 ID
     * @return 空响应结果
     */
    @PostMapping("/{jobId}/retry")
    ApiResponse<Void> retryJob(@PathVariable Long jobId);

    /**
     * 逻辑删除单个文件处理任务产物
     *
     * @param jobId 任务 ID
     * @return 空响应结果
     */
    @DeleteMapping("/{jobId}")
    ApiResponse<Void> deleteJob(@PathVariable Long jobId);

    /**
     * 批量逻辑删除文件处理任务产物
     *
     * @param request 批量删除任务请求参数
     * @return 空响应结果
     */
    @PostMapping("/batch-delete")
    ApiResponse<Void> batchDeleteJobs(@Valid @RequestBody FileJobBatchDeleteRequest request);
}
