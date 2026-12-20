package com.nep.yozora.interaction.review.controller;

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
import com.nep.yozora.interaction.review.model.dto.BatchDeleteReviewsRequest;
import com.nep.yozora.interaction.review.model.dto.BatchUpdateReviewStatusRequest;
import com.nep.yozora.interaction.review.model.dto.ReviewPageQuery;
import com.nep.yozora.interaction.review.model.dto.UpdateReviewStatusRequest;
import com.nep.yozora.interaction.review.model.vo.ReviewManageItemVO;
import com.nep.yozora.interaction.review.service.ReviewManageService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

/**
 * 管理端评价治理控制器
 */
@Tag(name = "评价管理接口")
@Validated
@RestController
@RequestMapping("/api/v1/admin/reviews")
@RequiredArgsConstructor
public class AdminReviewController {

    private final ReviewManageService reviewManageService;

    /**
     * 多维度分页检索未逻辑删除评价列表
     *
     * @param query 检索与分页参数
     * @return 评价治理分页响应
     */
    @Operation(summary = "分页检索评价列表")
    @GetMapping
    public ApiResponse<PageResult<ReviewManageItemVO>> pageReviews(
            @Valid @ParameterObject @ModelAttribute ReviewPageQuery query) {
        AuthContext.requireAdmin();
        return ApiResponse.success(reviewManageService.pageReviews(query));
    }

    /**
     * 更新单条评价治理状态（屏蔽或恢复）
     *
     * @param reviewId 评价 ID
     * @param request  状态更新请求参数
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "更新单条评价状态")
    @PutMapping("/{reviewId}/status")
    public ApiResponse<Void> updateStatus(
            @PathVariable @Positive(message = "评价 ID 必须大于 0") Long reviewId,
            @Valid @RequestBody UpdateReviewStatusRequest request) {
        AuthContext.requireAdmin();
        reviewManageService.updateStatus(reviewId, request.status());
        return ApiResponse.success();
    }

    /**
     * 批量更新评价治理状态（批量屏蔽或恢复）
     *
     * @param request 批量状态更新请求参数
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "批量更新评价状态")
    @PutMapping("/batch-status")
    public ApiResponse<Void> batchUpdateStatus(@Valid @RequestBody BatchUpdateReviewStatusRequest request) {
        AuthContext.requireAdmin();
        reviewManageService.batchUpdateStatus(request.reviewIds(), request.status());
        return ApiResponse.success();
    }

    /**
     * 逻辑删除单条评价
     *
     * @param reviewId 评价 ID
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "逻辑删除单条评价")
    @DeleteMapping("/{reviewId}")
    public ApiResponse<Void> deleteReview(
            @PathVariable @Positive(message = "评价 ID 必须大于 0") Long reviewId) {
        AuthContext.requireAdmin();
        reviewManageService.deleteReview(reviewId);
        return ApiResponse.success();
    }

    /**
     * 批量逻辑删除评价
     *
     * @param request 批量删除请求参数
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "批量逻辑删除评价")
    @PostMapping("/batch-delete")
    public ApiResponse<Void> batchDeleteReviews(@Valid @RequestBody BatchDeleteReviewsRequest request) {
        AuthContext.requireAdmin();
        reviewManageService.batchDeleteReviews(request.reviewIds());
        return ApiResponse.success();
    }
}
