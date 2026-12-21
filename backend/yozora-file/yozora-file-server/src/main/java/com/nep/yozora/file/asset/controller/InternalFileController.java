package com.nep.yozora.file.asset.controller;

import java.util.List;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.file.api.model.dto.FileBatchClaimRequest;
import com.nep.yozora.file.api.model.dto.FileBatchDeleteRequest;
import com.nep.yozora.file.api.model.dto.FileBatchQueryRequest;
import com.nep.yozora.file.api.model.dto.FileObjectDTO;
import com.nep.yozora.file.api.model.dto.FileRemoteImportRequest;
import com.nep.yozora.file.asset.service.FileAssetService;
import com.nep.yozora.file.asset.service.FileRemoteImportService;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

/**
 * 内部文件控制器
 * 提供跨服务文件查询、批量查询及逻辑删除接口
 */
@Hidden
@RestController
@RequestMapping("/internal/v1/files")
@RequiredArgsConstructor
public class InternalFileController {
    private final FileAssetService fileAssetService;
    private final FileRemoteImportService fileRemoteImportService;

    /**
     * 内部查询单个文件详情
     *
     * @param fileId 文件 ID
     * @return 文件数据传输对象响应
     */
    @GetMapping("/{fileId}")
    public ApiResponse<FileObjectDTO> getFile(@PathVariable @Positive(message = "文件 ID 必须大于 0") Long fileId) {
        // 查询并返回内部文件元数据
        return ApiResponse.success(fileAssetService.getInternalFile(fileId));
    }

    /**
     * 内部批量查询文件详情
     *
     * @param request 批量查询请求参数
     * @return 文件数据传输对象列表响应
     */
    @PostMapping("/batch-query")
    public ApiResponse<List<FileObjectDTO>> batchGetFiles(@Valid @RequestBody FileBatchQueryRequest request) {
        // 按文件 ID 列表批量获取内部文件元数据
        return ApiResponse.success(fileAssetService.batchGetInternalFiles(request.fileIds()));
    }

    /**
     * 内部批量校验并原子认领文件资产
     *
     * @param request 批量认领请求参数
     * @return 已认领的文件数据传输对象列表响应
     */
    @PostMapping("/batch-claim")
    public ApiResponse<List<FileObjectDTO>> batchClaimFiles(@Valid @RequestBody FileBatchClaimRequest request) {
        return ApiResponse.success(fileAssetService.batchClaimFiles(request.items()));
    }

    /**
     * 内部逻辑删除指定文件
     *
     * @param fileId 文件 ID
     * @return 空响应
     */
    @DeleteMapping("/{fileId}")
    public ApiResponse<Void> deleteFile(@PathVariable @Positive(message = "文件 ID 必须大于 0") Long fileId) {
        // 执行文件逻辑删除，物理对象由后台任务延迟清理
        fileAssetService.softDeleteFile(fileId);
        return ApiResponse.success();
    }

    /**
     * 批量删除文件
     *
     * @param request 批量删除文件请求参数
     * @return 统一响应结果
     */
    @PostMapping("/batch-delete")
    public ApiResponse<Void> batchDeleteFiles(@Valid @RequestBody FileBatchDeleteRequest request) {
        fileAssetService.batchSoftDeleteFiles(request.fileIds());
        return ApiResponse.success();
    }

    /**
     * 内部从白名单远程 URL 拉取图片并转存为待认领文件资产
     *
     * @param request 远程 URL 转存请求
     * @return 转存后的文件数据传输对象
     */
    @PostMapping("/import-url")
    public ApiResponse<FileObjectDTO> importFromUrl(@Valid @RequestBody FileRemoteImportRequest request) {
        return ApiResponse.success(fileRemoteImportService.importFromUrl(request));
    }
}