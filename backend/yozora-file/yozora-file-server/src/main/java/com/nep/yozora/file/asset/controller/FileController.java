package com.nep.yozora.file.asset.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.response.ApiResponse;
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
 * 用户端文件控制器
 * 提供文件直传预签名申请、上传完成确认及本人文件详情查询接口
 */
@Tag(name = "文件接口")
@RestController
@RequestMapping("/api/v1/files")
@RequiredArgsConstructor
public class FileController {
    private final FileUploadService fileUploadService;
    private final FileAssetService fileAssetService;

    /**
     * 申请文件预签名上传凭证
     *
     * @param request 预签名上传请求参数
     * @return 预签名上传结果响应
     */
    @Operation(summary = "申请文件预签名上传凭证")
    @PostMapping("/uploads/presign")
    public ApiResponse<PresignUploadVO> presignUpload(@Valid @RequestBody PresignUploadRequest request) {
        // 校验当前登录用户并生成直传预签名凭证
        return ApiResponse.success(fileUploadService.presignUpload(request, AuthContext.requireUser()));
    }

    /**
     * 确认文件上传完成
     *
     * @param fileId 文件 ID
     * @return 文件对象详情响应
     */
    @Operation(summary = "确认文件上传完成")
    @PostMapping("/uploads/{fileId}/complete")
    public ApiResponse<FileObjectVO> completeUpload(@PathVariable @Positive(message = "文件 ID 必须大于 0") Long fileId) {
        // 校验当前登录用户并触发上传完成校验
        return ApiResponse.success(fileUploadService.completeUpload(fileId, AuthContext.requireUser()));
    }

    /**
     * 查询本人文件详情
     *
     * @param fileId 文件 ID
     * @return 文件对象详情响应
     */
    @Operation(summary = "查询本人文件详情")
    @GetMapping("/{fileId}")
    public ApiResponse<FileObjectVO> getFile(@PathVariable @Positive(message = "文件 ID 必须大于 0") Long fileId) {
        // 校验当前登录用户并获取归属文件信息
        return ApiResponse.success(fileAssetService.getUserFile(fileId, AuthContext.requireUser()));
    }
}