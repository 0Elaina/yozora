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

import com.nep.yozora.common.core.context.AuthAccount;
import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.request.PageQuery;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.interaction.comment.model.dto.CreateCommentRequest;
import com.nep.yozora.interaction.comment.model.dto.CreateReplyRequest;
import com.nep.yozora.interaction.comment.model.dto.PublicCommentPageQuery;
import com.nep.yozora.interaction.comment.model.vo.CommentReplyVO;
import com.nep.yozora.interaction.comment.model.vo.CommentVO;
import com.nep.yozora.interaction.comment.model.vo.MyCommentItemVO;
import com.nep.yozora.interaction.comment.service.CommentQueryService;
import com.nep.yozora.interaction.comment.service.CommentService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

/**
 * C 端评论、回复与点赞控制器
 */
@Tag(name = "评论与回复接口")
@Validated
@RestController
@RequestMapping("/api/v1/comments")
@RequiredArgsConstructor
public class CommentController {

    private final CommentService commentService;
    private final CommentQueryService commentQueryService;

    /**
     * 公开分页查询指定番剧或分集的主楼评论列表（附带每条前 3 条预览回复）
     *
     * @param query 目标、排序与分页参数
     * @return 主楼评论分页响应
     */
    @Operation(summary = "分页查询主楼评论列表")
    @GetMapping
    public ApiResponse<PageResult<CommentVO>> pageRootComments(
            @Valid @ParameterObject @ModelAttribute PublicCommentPageQuery query) {
        AuthAccount account = AuthContext.currentAccount();
        Long currentUserId = account != null && account.isUserAccount() ? account.accountId() : null;
        return ApiResponse.success(commentQueryService.pageRootComments(query, currentUserId));
    }

    /**
     * 公开按时间正序分页查询指定正常主楼下的子回复
     *
     * @param rootId 主楼评论 ID
     * @param query  分页参数
     * @return 子回复分页响应
     */
    @Operation(summary = "分页查询主楼子回复列表")
    @GetMapping("/{rootId}/replies")
    public ApiResponse<PageResult<CommentReplyVO>> pageReplies(
            @PathVariable @Positive(message = "主楼评论 ID 必须大于 0") Long rootId,
            @Valid @ParameterObject @ModelAttribute PageQuery query) {
        AuthAccount account = AuthContext.currentAccount();
        Long currentUserId = account != null && account.isUserAccount() ? account.accountId() : null;
        return ApiResponse.success(commentQueryService.pageReplies(rootId, query, currentUserId));
    }

    /**
     * 分页查询当前用户的「我的评论」列表
     *
     * @param query 分页参数
     * @return 我的评论分页响应
     */
    @Operation(summary = "分页查询我的评论")
    @GetMapping("/me")
    public ApiResponse<PageResult<MyCommentItemVO>> pageMyComments(
            @Valid @ParameterObject @ModelAttribute PageQuery query) {
        return ApiResponse.success(commentQueryService.pageMyComments(AuthContext.requireUser().accountId(), query));
    }

    /**
     * 普通用户发表主楼评论
     *
     * @param request 发表主楼请求参数
     * @return 新建主楼评论响应
     */
    @Operation(summary = "发表主楼评论")
    @PostMapping
    public ApiResponse<CommentVO> createComment(@Valid @RequestBody CreateCommentRequest request) {
        return ApiResponse.success(commentService.createComment(AuthContext.requireUser().accountId(), request));
    }

    /**
     * 普通用户回复指定评论（主楼或子回复）
     *
     * @param commentId 被回复评论 ID
     * @param request   回复请求参数
     * @return 新建子回复响应
     */
    @Operation(summary = "回复评论")
    @PostMapping("/{commentId}/replies")
    public ApiResponse<CommentReplyVO> createReply(
            @PathVariable @Positive(message = "评论 ID 必须大于 0") Long commentId,
            @Valid @RequestBody CreateReplyRequest request) {
        return ApiResponse.success(
                commentService.createReply(AuthContext.requireUser().accountId(), commentId, request));
    }

    /**
     * 普通用户逻辑删除本人正常评论
     *
     * @param commentId 评论 ID
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "删除本人评论")
    @DeleteMapping("/{commentId}")
    public ApiResponse<Void> deleteOwnComment(
            @PathVariable @Positive(message = "评论 ID 必须大于 0") Long commentId) {
        commentService.deleteOwnComment(AuthContext.requireUser().accountId(), commentId);
        return ApiResponse.success();
    }

    /**
     * 普通用户幂等点赞指定评论
     *
     * @param commentId 评论 ID
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "点赞评论")
    @PutMapping("/{commentId}/like")
    public ApiResponse<Void> likeComment(
            @PathVariable @Positive(message = "评论 ID 必须大于 0") Long commentId) {
        commentService.likeComment(AuthContext.requireUser().accountId(), commentId);
        return ApiResponse.success();
    }

    /**
     * 普通用户幂等取消点赞指定评论
     *
     * @param commentId 评论 ID
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "取消点赞评论")
    @DeleteMapping("/{commentId}/like")
    public ApiResponse<Void> unlikeComment(
            @PathVariable @Positive(message = "评论 ID 必须大于 0") Long commentId) {
        commentService.unlikeComment(AuthContext.requireUser().accountId(), commentId);
        return ApiResponse.success();
    }
}
