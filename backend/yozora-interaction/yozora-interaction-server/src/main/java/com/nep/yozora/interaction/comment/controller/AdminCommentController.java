package com.nep.yozora.interaction.comment.controller;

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
import com.nep.yozora.interaction.comment.model.dto.BatchDeleteCommentsRequest;
import com.nep.yozora.interaction.comment.model.dto.BatchUpdateCommentStatusRequest;
import com.nep.yozora.interaction.comment.model.dto.CommentPageQuery;
import com.nep.yozora.interaction.comment.model.dto.UpdateCommentStatusRequest;
import com.nep.yozora.interaction.comment.model.vo.CommentManageItemVO;
import com.nep.yozora.interaction.comment.service.CommentManageService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

/**
 * 管理端评论治理控制器
 */
@Tag(name = "评论管理接口")
@Validated
@RestController
@RequestMapping("/api/v1/admin/comments")
@RequiredArgsConstructor
public class AdminCommentController {

    private final CommentManageService commentManageService;

    /**
     * 多维度分页检索未逻辑删除评论列表
     *
     * @param query 检索与分页参数
     * @return 评论治理分页响应
     */
    @Operation(summary = "分页检索评论列表")
    @GetMapping
    public ApiResponse<PageResult<CommentManageItemVO>> pageComments(
            @Valid @ParameterObject @ModelAttribute CommentPageQuery query) {
        AuthContext.requireAdmin();
        return ApiResponse.success(commentManageService.pageComments(query));
    }

    /**
     * 更新单条评论治理状态（屏蔽或恢复）
     *
     * @param commentId 评论 ID
     * @param request   状态更新请求参数
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "更新单条评论状态")
    @PutMapping("/{commentId}/status")
    public ApiResponse<Void> updateStatus(
            @PathVariable @Positive(message = "评论 ID 必须大于 0") Long commentId,
            @Valid @RequestBody UpdateCommentStatusRequest request) {
        AuthContext.requireAdmin();
        commentManageService.updateStatus(commentId, request.status());
        return ApiResponse.success();
    }

    /**
     * 批量更新评论治理状态（批量屏蔽或恢复）
     *
     * @param request 批量状态更新请求参数
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "批量更新评论状态")
    @PutMapping("/batch-status")
    public ApiResponse<Void> batchUpdateStatus(@Valid @RequestBody BatchUpdateCommentStatusRequest request) {
        AuthContext.requireAdmin();
        commentManageService.batchUpdateStatus(request.commentIds(), request.status());
        return ApiResponse.success();
    }

    /**
     * 逻辑删除单条评论（删主楼时级联删除未删子回复）
     *
     * @param commentId 评论 ID
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "逻辑删除单条评论")
    @DeleteMapping("/{commentId}")
    public ApiResponse<Void> deleteComment(
            @PathVariable @Positive(message = "评论 ID 必须大于 0") Long commentId) {
        AuthContext.requireAdmin();
        commentManageService.deleteComment(commentId);
        return ApiResponse.success();
    }

    /**
     * 批量逻辑删除评论（删主楼时级联删除未删子回复）
     *
     * @param request 批量删除请求参数
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "批量逻辑删除评论")
    @PostMapping("/batch-delete")
    public ApiResponse<Void> batchDeleteComments(@Valid @RequestBody BatchDeleteCommentsRequest request) {
        AuthContext.requireAdmin();
        commentManageService.batchDeleteComments(request.commentIds());
        return ApiResponse.success();
    }
}
