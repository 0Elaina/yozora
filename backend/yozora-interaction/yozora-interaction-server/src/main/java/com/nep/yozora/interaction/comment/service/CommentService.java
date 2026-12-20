package com.nep.yozora.interaction.comment.service;

import com.nep.yozora.interaction.comment.model.dto.CreateCommentRequest;
import com.nep.yozora.interaction.comment.model.dto.CreateReplyRequest;
import com.nep.yozora.interaction.comment.model.vo.CommentReplyVO;
import com.nep.yozora.interaction.comment.model.vo.CommentVO;

public interface CommentService {

    /**
     * 普通用户在番剧讨论区或分集评论区发表主楼评论
     *
     * @param userId  发表用户 ID
     * @param request 发表主楼请求参数
     * @return 新建主楼评论视图
     */
    CommentVO createComment(Long userId, CreateCommentRequest request);

    /**
     * 普通用户回复指定正常评论（主楼或子回复）
     *
     * @param userId    回复用户 ID
     * @param commentId 被回复评论 ID
     * @param request   回复请求参数
     * @return 新建子回复视图
     */
    CommentReplyVO createReply(Long userId, Long commentId, CreateReplyRequest request);

    /**
     * 普通用户逻辑删除本人正常评论（删主楼时级联逻辑删除未删子回复）
     *
     * @param userId    当前普通用户 ID
     * @param commentId 评论 ID
     */
    void deleteOwnComment(Long userId, Long commentId);

    /**
     * 普通用户幂等点赞指定可见评论
     *
     * @param userId    用户 ID
     * @param commentId 评论 ID
     */
    void likeComment(Long userId, Long commentId);

    /**
     * 普通用户幂等取消点赞指定评论
     *
     * @param userId    用户 ID
     * @param commentId 评论 ID
     */
    void unlikeComment(Long userId, Long commentId);
}
