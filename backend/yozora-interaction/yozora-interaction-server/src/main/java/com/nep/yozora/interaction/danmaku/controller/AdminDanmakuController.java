package com.nep.yozora.interaction.danmaku.controller;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.interaction.danmaku.model.dto.BatchDeleteDanmakusRequest;
import com.nep.yozora.interaction.danmaku.model.dto.BatchUpdateDanmakuStatusRequest;
import com.nep.yozora.interaction.danmaku.model.dto.DanmakuPageQuery;
import com.nep.yozora.interaction.danmaku.model.dto.UpdateDanmakuStatusRequest;
import com.nep.yozora.interaction.danmaku.model.vo.DanmakuManageItemVO;
import com.nep.yozora.interaction.danmaku.service.DanmakuManageService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

/**
 * 管理端弹幕治理控制器
 */
@Tag(name = "弹幕管理接口")
@Validated
@RestController
@RequestMapping("/api/v1/admin/danmakus")
@RequiredArgsConstructor
public class AdminDanmakuController {

    private final DanmakuManageService danmakuManageService;

    /**
     * 多维度分页检索未逻辑删除弹幕列表
     *
     * @param query 检索与分页参数
     * @return 弹幕治理分页响应
     */
    @Operation(summary = "分页检索弹幕列表")
    @GetMapping
    public ApiResponse<PageResult<DanmakuManageItemVO>> pageDanmakus(
            @Valid @ParameterObject @ModelAttribute DanmakuPageQuery query) {
        AuthContext.requireAdmin();
        return ApiResponse.success(danmakuManageService.pageDanmakus(query));
    }

    /**
     * 更新单条弹幕治理状态（隐藏或恢复）
     *
     * @param danmakuId 弹幕 ID
     * @param request   状态更新请求参数
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "更新单条弹幕状态")
    @PutMapping("/{danmakuId}/status")
    public ApiResponse<Void> updateStatus(
            @PathVariable @Positive(message = "弹幕 ID 必须大于 0") Long danmakuId,
            @Valid @RequestBody UpdateDanmakuStatusRequest request) {
        AuthContext.requireAdmin();
        danmakuManageService.updateStatus(danmakuId, request.status());
        return ApiResponse.success();
    }

    /**
     * 批量更新弹幕治理状态（批量隐藏或恢复）
     *
     * @param request 批量状态更新请求参数
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "批量更新弹幕状态")
    @PutMapping("/batch-status")
    public ApiResponse<Void> batchUpdateStatus(@Valid @RequestBody BatchUpdateDanmakuStatusRequest request) {
        AuthContext.requireAdmin();
        danmakuManageService.batchUpdateStatus(request.danmakuIds(), request.status());
        return ApiResponse.success();
    }

    /**
     * 逻辑删除单条弹幕
     *
     * @param danmakuId 弹幕 ID
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "逻辑删除单条弹幕")
    @DeleteMapping("/{danmakuId}")
    public ApiResponse<Void> deleteDanmaku(
            @PathVariable @Positive(message = "弹幕 ID 必须大于 0") Long danmakuId) {
        AuthContext.requireAdmin();
        danmakuManageService.deleteDanmaku(danmakuId);
        return ApiResponse.success();
    }

    /**
     * 批量逻辑删除弹幕
     *
     * @param request 批量删除请求参数
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "批量逻辑删除弹幕")
    @PostMapping("/batch-delete")
    public ApiResponse<Void> batchDeleteDanmakus(@Valid @RequestBody BatchDeleteDanmakusRequest request) {
        AuthContext.requireAdmin();
        danmakuManageService.batchDeleteDanmakus(request.danmakuIds());
        return ApiResponse.success();
    }
}
