package com.nep.yozora.interaction.comment.service;

import java.util.List;

import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.interaction.comment.model.dto.CommentPageQuery;
import com.nep.yozora.interaction.comment.model.enums.CommentStatus;
import com.nep.yozora.interaction.comment.model.vo.CommentManageItemVO;

public interface CommentManageService {

    /**
     * 多维度分页检索未逻辑删除的评论列表
     *
     * @param query 检索与分页参数
     * @return 评论治理分页结果
     */
    PageResult<CommentManageItemVO> pageComments(CommentPageQuery query);

    /**
     * 更新单条未逻辑删除评论的治理状态（NORMAL / BLOCKED）
     *
     * @param commentId    评论 ID
     * @param targetStatus 目标状态
     */
    void updateStatus(Long commentId, CommentStatus targetStatus);

    /**
     * 批量更新未逻辑删除评论的治理状态（NORMAL / BLOCKED）
     *
     * @param commentIds   评论 ID 列表
     * @param targetStatus 目标状态
     */
    void batchUpdateStatus(List<Long> commentIds, CommentStatus targetStatus);

    /**
     * 逻辑删除单条未删除评论（删主楼时级联删除未删子回复）
     *
     * @param commentId 评论 ID
     */
    void deleteComment(Long commentId);

    /**
     * 批量逻辑删除未删除评论（删主楼时级联删除未删子回复）
     *
     * @param commentIds 评论 ID 列表
     */
    void batchDeleteComments(List<Long> commentIds);
}
