package com.nep.yozora.interaction.comment.model.dto;

import com.nep.yozora.common.core.request.PageQuery;
import com.nep.yozora.interaction.comment.model.enums.CommentSort;
import com.nep.yozora.interaction.comment.model.enums.CommentTargetType;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;

/**
 * 公开主楼评论分页查询参数
 */
@Getter
@Setter
public class PublicCommentPageQuery extends PageQuery {

    @NotNull(message = "评论目标类型不能为空")
    private CommentTargetType targetType;

    @NotNull(message = "评论目标 ID 不能为空")
    @Positive(message = "评论目标 ID 必须大于 0")
    private Long targetId;

    private CommentSort sort = CommentSort.HOT;

    public CommentSort resolveSort() {
        return sort != null ? sort : CommentSort.HOT;
    }
}
