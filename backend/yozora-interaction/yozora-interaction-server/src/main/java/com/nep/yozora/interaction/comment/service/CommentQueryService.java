package com.nep.yozora.interaction.comment.service;

import com.nep.yozora.common.core.request.PageQuery;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.interaction.comment.model.dto.PublicCommentPageQuery;
import com.nep.yozora.interaction.comment.model.vo.CommentReplyVO;
import com.nep.yozora.interaction.comment.model.vo.CommentVO;
import com.nep.yozora.interaction.comment.model.vo.MyCommentItemVO;

public interface CommentQueryService {

    /**
     * 公开分页查询指定目标的主楼评论列表（附带每条主楼前 3 条预览子回复）
     *
     * @param query         目标、排序与分页参数
     * @param currentUserId 当前普通用户 ID，未登录或非普通用户时为 null
     * @return 主楼评论分页结果
     */
    PageResult<CommentVO> pageRootComments(PublicCommentPageQuery query, Long currentUserId);

    /**
     * 公开按时间正序分页查询指定正常主楼下的全部子回复
     *
     * @param rootId        主楼评论 ID
     * @param query         分页参数
     * @param currentUserId 当前普通用户 ID，未登录或非普通用户时为 null
     * @return 子回复分页结果
     */
    PageResult<CommentReplyVO> pageReplies(Long rootId, PageQuery query, Long currentUserId);

    /**
     * 普通用户分页查看本人全部未删除评论（含主楼、子回复与已屏蔽记录）
     *
     * @param userId 用户 ID
     * @param query  分页参数
     * @return 我的评论分页结果
     */
    PageResult<MyCommentItemVO> pageMyComments(Long userId, PageQuery query);
}
