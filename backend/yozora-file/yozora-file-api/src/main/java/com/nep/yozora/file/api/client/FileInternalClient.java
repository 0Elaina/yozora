package com.nep.yozora.file.api.client;

import java.util.List;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.file.api.model.dto.FileBatchClaimRequest;
import com.nep.yozora.file.api.model.dto.FileBatchDeleteRequest;
import com.nep.yozora.file.api.model.dto.FileBatchQueryRequest;
import com.nep.yozora.file.api.model.dto.FileObjectDTO;
import com.nep.yozora.file.api.model.dto.FileRemoteImportRequest;

import jakarta.validation.Valid;

/**
 * 文件服务内部调用客户端
 */
@FeignClient(name = "yozora-file", contextId = "fileInternalClient", path = "/internal/v1/files")
public interface FileInternalClient {

    /**
     * 根据文件ID查询单个文件信息
     *
     * @param fileId 文件ID
     * @return 文件对象响应结果
     */
    @GetMapping("/{fileId}")
    ApiResponse<FileObjectDTO> getFile(@PathVariable Long fileId);

    /**
     * 批量查询文件信息
     *
     * @param request 批量查询请求参数
     * @return 文件对象列表响应结果
     */
    @PostMapping("/batch-query")
    ApiResponse<List<FileObjectDTO>> batchGetFiles(@Valid @RequestBody FileBatchQueryRequest request);

    /**
     * 批量校验并原子认领文件资产
     *
     * @param request 批量认领请求参数
     * @return 认领成功的文件对象列表响应结果
     */
    @PostMapping("/batch-claim")
    ApiResponse<List<FileObjectDTO>> batchClaimFiles(@Valid @RequestBody FileBatchClaimRequest request);

    /**
     * 根据文件ID删除指定文件
     *
     * @param fileId 文件ID
     * @return 空响应结果
     */
    @DeleteMapping("/{fileId}")
    ApiResponse<Void> deleteFile(@PathVariable Long fileId);

    /**
     * 批量删除文件
     *
     * @param request 批量删除文件请求参数
     * @return 统一响应结果
     */
    @PostMapping("/batch-delete")
    ApiResponse<Void> batchDeleteFiles(@Valid @RequestBody FileBatchDeleteRequest request);

    /**
     * 从白名单允许的远程 URL 拉取文件并转存至对象存储
     *
     * @param request 远程 URL 转存请求
     * @return 转存后的文件对象信息（待上游通过 batch-claim 认领）
     */
    @PostMapping("/import-url")
    ApiResponse<FileObjectDTO> importFromUrl(@Valid @RequestBody FileRemoteImportRequest request);
}