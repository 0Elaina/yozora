package com.nep.yozora.interaction.review.controller;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.common.core.context.AuthAccount;
import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.request.PageQuery;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.interaction.review.model.dto.PublicReviewPageQuery;
import com.nep.yozora.interaction.review.model.dto.SaveReviewRequest;
import com.nep.yozora.interaction.review.model.vo.MyReviewItemVO;
import com.nep.yozora.interaction.review.model.vo.MyReviewSummaryVO;
import com.nep.yozora.interaction.review.model.vo.ReviewVO;
import com.nep.yozora.interaction.review.service.ReviewService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

/**
 * C 端番剧评分、短评与点赞控制器
 */
@Tag(name = "评分与短评接口")
@Validated
@RestController
@RequestMapping("/api/v1/reviews")
@RequiredArgsConstructor
public class ReviewController {

    private final ReviewService reviewService;

    /**
     * 幂等发表或修改当前用户对指定番剧的评分与短评
     *
     * @param animeId 番剧 ID
     * @param request 评分与短评请求参数
     * @return 最新个人评价摘要响应
     */
    @Operation(summary = "发表或修改番剧评分与短评")
    @PutMapping("/animes/{animeId}")
    public ApiResponse<MyReviewSummaryVO> saveReview(
            @PathVariable @Positive(message = "番剧 ID 必须大于 0") Long animeId,
            @Valid @RequestBody SaveReviewRequest request) {
        return ApiResponse.success(
                reviewService.saveReview(AuthContext.requireUser().accountId(), animeId, request));
    }

    /**
     * 逻辑删除当前用户本人正常评价
     *
     * @param reviewId 评价 ID
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "删除本人评价")
    @DeleteMapping("/{reviewId}")
    public ApiResponse<Void> deleteOwnReview(
            @PathVariable @Positive(message = "评价 ID 必须大于 0") Long reviewId) {
        reviewService.deleteOwnReview(AuthContext.requireUser().accountId(), reviewId);
        return ApiResponse.success();
    }

    /**
     * 公开分页查询指定番剧的短评列表
     *
     * @param animeId 番剧 ID
     * @param query   分页与排序参数
     * @return 短评分页响应
     */
    @Operation(summary = "分页查询番剧短评列表")
    @GetMapping("/animes/{animeId}")
    public ApiResponse<PageResult<ReviewVO>> pageAnimeReviews(
            @PathVariable @Positive(message = "番剧 ID 必须大于 0") Long animeId,
            @Valid @ParameterObject @ModelAttribute PublicReviewPageQuery query) {
        AuthAccount account = AuthContext.currentAccount();
        Long currentUserId = account != null && account.isUserAccount() ? account.accountId() : null;
        return ApiResponse.success(reviewService.pageAnimeReviews(animeId, query, currentUserId));
    }

    /**
     * 分页查询当前用户的「我的评价」列表
     *
     * @param query 分页参数
     * @return 我的评价分页响应
     */
    @Operation(summary = "分页查询我的评价")
    @GetMapping("/me")
    public ApiResponse<PageResult<MyReviewItemVO>> pageMyReviews(
            @Valid @ParameterObject @ModelAttribute PageQuery query) {
        return ApiResponse.success(reviewService.pageMyReviews(AuthContext.requireUser().accountId(), query));
    }

    /**
     * 幂等点赞指定短评
     *
     * @param reviewId 评价 ID
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "点赞短评")
    @PutMapping("/{reviewId}/like")
    public ApiResponse<Void> likeReview(
            @PathVariable @Positive(message = "评价 ID 必须大于 0") Long reviewId) {
        reviewService.likeReview(AuthContext.requireUser().accountId(), reviewId);
        return ApiResponse.success();
    }

    /**
     * 幂等取消点赞指定短评
     *
     * @param reviewId 评价 ID
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "取消点赞短评")
    @DeleteMapping("/{reviewId}/like")
    public ApiResponse<Void> unlikeReview(
            @PathVariable @Positive(message = "评价 ID 必须大于 0") Long reviewId) {
        reviewService.unlikeReview(AuthContext.requireUser().accountId(), reviewId);
        return ApiResponse.success();
    }
}
