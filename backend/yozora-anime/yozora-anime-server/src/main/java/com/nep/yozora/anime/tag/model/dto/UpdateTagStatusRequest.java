package com.nep.yozora.anime.tag.model.dto;

import com.nep.yozora.anime.tag.model.enums.TagStatus;

import jakarta.validation.constraints.NotNull;

/**
 * 管理端更新单个标签状态请求
 */
public record UpdateTagStatusRequest(
        @NotNull(message = "标签状态不能为空")
        TagStatus status) {
}
