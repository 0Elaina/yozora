package com.nep.yozora.file.asset.controller;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.file.asset.model.dto.FileQuery;
import com.nep.yozora.file.asset.model.dto.PresignUploadRequest;
import com.nep.yozora.file.asset.model.vo.FileObjectVO;
import com.nep.yozora.file.asset.model.vo.PresignUploadVO;
import com.nep.yozora.file.asset.service.FileAssetService;
import com.nep.yozora.file.asset.service.FileUploadService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

/**
 * 管理端文件控制器
 * 提供管理端文件预签名上传、分页检索、详情查询及逻辑删除接口
 */
@Tag(name = "文件管理接口")
@RestController
@RequestMapping("/api/v1/admin/files")
@RequiredArgsConstructor
public class AdminFileController {
    private final FileUploadService fileUploadService;
    private final FileAssetService fileAssetService;

    /**
     * 申请管理端文件预签名上传凭证
     *
     * @param request 预签名上传请求参数
     * @return 预签名上传结果响应
     */
    @Operation(summary = "申请管理端文件预签名上传凭证")
    @PostMapping("/uploads/presign")
    public ApiResponse<PresignUploadVO> presignUpload(@Valid @RequestBody PresignUploadRequest request) {
        return ApiResponse.success(fileUploadService.presignUpload(request, AuthContext.requireAdmin()));
    }

    /**
     * 确认管理端文件上传完成
     *
     * @param fileId 文件 ID
     * @return 文件对象详情响应
     */
    @Operation(summary = "确认管理端文件上传完成")
    @PostMapping("/uploads/{fileId}/complete")
    public ApiResponse<FileObjectVO> completeUpload(@PathVariable @Positive(message = "文件 ID 必须大于 0") Long fileId) {
        return ApiResponse.success(fileUploadService.completeUpload(fileId, AuthContext.requireAdmin()));
    }

    /**
     * 分页查询文件资产列表
     *
     * @param query 分页与筛选条件
     * @return 文件分页结果响应
     */
    @Operation(summary = "分页查询文件资产列表")
    @GetMapping
    public ApiResponse<PageResult<FileObjectVO>> pageFiles(@Valid @ParameterObject @ModelAttribute FileQuery query) {
        AuthContext.requireAdmin();
        return ApiResponse.success(fileAssetService.pageFiles(query));
    }

    /**
     * 查询任意文件资产详情
     *
     * @param fileId 文件 ID
     * @return 文件对象详情响应
     */
    @Operation(summary = "查询文件资产详情")
    @GetMapping("/{fileId}")
    public ApiResponse<FileObjectVO> getFile(@PathVariable @Positive(message = "文件 ID 必须大于 0") Long fileId) {
        AuthContext.requireAdmin();
        return ApiResponse.success(fileAssetService.getFile(fileId));
    }

    /**
     * 逻辑删除指定文件资产
     *
     * @param fileId 文件 ID
     * @return 空响应
     */
    @Operation(summary = "逻辑删除文件资产")
    @DeleteMapping("/{fileId}")
    public ApiResponse<Void> deleteFile(@PathVariable @Positive(message = "文件 ID 必须大于 0") Long fileId) {
        AuthContext.requireAdmin();
        fileAssetService.softDeleteFile(fileId);
        return ApiResponse.success();
    }
}
