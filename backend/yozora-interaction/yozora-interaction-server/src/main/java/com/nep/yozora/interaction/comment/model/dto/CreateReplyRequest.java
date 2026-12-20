package com.nep.yozora.interaction.comment.model.dto;

import com.nep.yozora.interaction.comment.constants.CommentConstants;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 发表楼中楼子回复请求参数
 */
public record CreateReplyRequest(
        @NotBlank(message = "回复内容不能为空")
        @Size(max = CommentConstants.CONTENT_MAX_LENGTH, message = "回复内容长度不能超过 1000 个字符")
        @Pattern(regexp = CommentConstants.CONTENT_NO_ILLEGAL_CTRL_PATTERN, message = "回复内容不能包含非法控制字符")
        String content) {

    public CreateReplyRequest {
        if (content != null) {
            content = content.replace("\r\n", "\n").replace('\r', '\n').strip();
        }
    }
}
