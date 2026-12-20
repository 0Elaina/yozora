package com.nep.yozora.interaction.comment.model.dto;

import com.nep.yozora.interaction.comment.constants.CommentConstants;
import com.nep.yozora.interaction.comment.model.enums.CommentTargetType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 发表主楼评论请求参数
 */
public record CreateCommentRequest(
        @NotNull(message = "评论目标类型不能为空")
        CommentTargetType targetType,

        @NotNull(message = "评论目标 ID 不能为空")
        @Positive(message = "评论目标 ID 必须大于 0")
        Long targetId,

        @NotBlank(message = "评论内容不能为空")
        @Size(max = CommentConstants.CONTENT_MAX_LENGTH, message = "评论内容长度不能超过 1000 个字符")
        @Pattern(regexp = CommentConstants.CONTENT_NO_ILLEGAL_CTRL_PATTERN, message = "评论内容不能包含非法控制字符")
        String content) {

    public CreateCommentRequest {
        if (content != null) {
            content = content.replace("\r\n", "\n").replace('\r', '\n').strip();
        }
    }
}
