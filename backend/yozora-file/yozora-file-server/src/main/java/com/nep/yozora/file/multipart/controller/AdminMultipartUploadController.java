package com.nep.yozora.file.multipart.controller;

import java.util.List;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.file.asset.model.vo.FileObjectVO;
import com.nep.yozora.file.multipart.model.dto.CompleteMultipartUploadRequest;
import com.nep.yozora.file.multipart.model.dto.InitMultipartUploadRequest;
import com.nep.yozora.file.multipart.model.dto.PresignMultipartPartsRequest;
import com.nep.yozora.file.multipart.model.vo.InitMultipartUploadVO;
import com.nep.yozora.file.multipart.model.vo.MultipartSessionPartsVO;
import com.nep.yozora.file.multipart.model.vo.PresignedPartVO;
import com.nep.yozora.file.multipart.service.MultipartCompleteService;
import com.nep.yozora.file.multipart.service.MultipartUploadService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

/**
 * 管理端分片上传控制器
 * 提供大文件分片上传初始化、批量分片预签名、断点续传进度查询、合片转正与会话中止接口
 */
@Tag(name = "管理端分片上传接口")
@RestController
@RequestMapping("/api/v1/admin/files/multipart")
@RequiredArgsConstructor
public class AdminMultipartUploadController {
    private final MultipartUploadService multipartUploadService;
    private final MultipartCompleteService multipartCompleteService;

    /**
     * 初始化分片上传会话
     *
     * @param request 初始化分片上传请求参数
     * @return 分片上传会话信息响应
     */
    @Operation(summary = "初始化分片上传会话")
    @PostMapping("/init")
    public ApiResponse<InitMultipartUploadVO> initUpload(@Valid @RequestBody InitMultipartUploadRequest request) {
        return ApiResponse.success(multipartUploadService.initUpload(request, AuthContext.requireAdmin()));
    }

    /**
     * 批量申请分片预签名上传链接
     *
     * @param sessionId 分片上传会话 ID
     * @param request   待签发分片编号列表请求参数
     * @return 分片预签名上传链接列表响应
     */
    @Operation(summary = "批量申请分片预签名上传链接")
    @PostMapping("/{sessionId}/parts/presign")
    public ApiResponse<List<PresignedPartVO>> presignParts(
            @PathVariable @Positive(message = "分片上传会话 ID 必须大于 0") Long sessionId,
            @Valid @RequestBody PresignMultipartPartsRequest request) {
        return ApiResponse.success(multipartUploadService.presignParts(sessionId, request, AuthContext.requireAdmin()));
    }

    /**
     * 查询分片上传进度与已传分片列表
     *
     * @param sessionId 分片上传会话 ID
     * @return 会话元数据与已上传分片列表响应
     */
    @Operation(summary = "查询分片上传进度与已传分片列表")
    @GetMapping("/{sessionId}/parts")
    public ApiResponse<MultipartSessionPartsVO> listParts(
            @PathVariable @Positive(message = "分片上传会话 ID 必须大于 0") Long sessionId) {
        return ApiResponse.success(multipartUploadService.listParts(sessionId, AuthContext.requireAdmin()));
    }

    /**
     * 确认合并分片并转正为文件资产
     *
     * @param sessionId 分片上传会话 ID
     * @param request   已完成分片清单请求参数
     * @return 转正后的文件对象详情响应
     */
    @Operation(summary = "确认合并分片并转正为文件资产")
    @PostMapping("/{sessionId}/complete")
    public ApiResponse<FileObjectVO> completeUpload(
            @PathVariable @Positive(message = "分片上传会话 ID 必须大于 0") Long sessionId,
            @Valid @RequestBody CompleteMultipartUploadRequest request) {
        return ApiResponse.success(
                multipartCompleteService.completeUpload(sessionId, request, AuthContext.requireAdmin()));
    }

    /**
     * 中止分片上传会话并回收远端未合并分片
     *
     * @param sessionId 分片上传会话 ID
     * @return 空响应
     */
    @Operation(summary = "中止分片上传会话")
    @DeleteMapping("/{sessionId}")
    public ApiResponse<Void> abortUpload(
            @PathVariable @Positive(message = "分片上传会话 ID 必须大于 0") Long sessionId) {
        multipartUploadService.abortUpload(sessionId, AuthContext.requireAdmin());
        return ApiResponse.success();
    }
}
