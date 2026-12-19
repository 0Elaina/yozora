package com.nep.yozora.interaction.watch.controller;

import java.util.List;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.request.PageQuery;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.interaction.watch.model.dto.BatchDeleteWatchHistoriesRequest;
import com.nep.yozora.interaction.watch.model.vo.WatchHistoryItemVO;
import com.nep.yozora.interaction.watch.service.WatchHistoryService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

/**
 * C 端番剧观看历史控制器
 */
@Tag(name = "观看历史接口")
@Validated
@RestController
@RequestMapping("/api/v1/watch-histories")
@RequiredArgsConstructor
public class WatchHistoryController {

    private final WatchHistoryService watchHistoryService;

    /**
     * 分页查询当前用户的观看历史列表
     *
     * @param query 分页查询参数
     * @return 观看历史卡片分页响应
     */
    @Operation(summary = "分页查询我的观看历史")
    @GetMapping
    public ApiResponse<PageResult<WatchHistoryItemVO>> pageHistories(
            @Valid @ParameterObject @ModelAttribute PageQuery query) {
        return ApiResponse.success(
                watchHistoryService.pageHistories(AuthContext.requireUser().accountId(), query));
    }

    /**
     * 删除当前用户指定番剧的观看历史（不清除分集进度）
     *
     * @param animeId 番剧 ID
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "删除单条观看历史")
    @DeleteMapping("/{animeId}")
    public ApiResponse<Void> deleteHistory(
            @PathVariable @Positive(message = "番剧 ID 必须大于 0") Long animeId) {
        watchHistoryService.deleteHistories(AuthContext.requireUser().accountId(), List.of(animeId));
        return ApiResponse.success();
    }

    /**
     * 批量删除当前用户的观看历史（不清除分集进度）
     *
     * @param request 批量删除请求参数
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "批量删除观看历史")
    @PostMapping("/batch-delete")
    public ApiResponse<Void> batchDeleteHistories(
            @Valid @RequestBody BatchDeleteWatchHistoriesRequest request) {
        watchHistoryService.deleteHistories(AuthContext.requireUser().accountId(), request.animeIds());
        return ApiResponse.success();
    }

    /**
     * 清空当前用户的全部观看历史（不清除分集进度）
     *
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "清空全部观看历史")
    @DeleteMapping
    public ApiResponse<Void> clearHistories() {
        watchHistoryService.clearHistories(AuthContext.requireUser().accountId());
        return ApiResponse.success();
    }
}
