package com.nep.yozora.anime.catalog.model.dto;

import com.nep.yozora.anime.catalog.model.enums.PublishStatus;

import jakarta.validation.constraints.NotNull;

/**
 * 管理端更新单个番剧上下架状态请求
 */
public record UpdateAnimePublishStatusRequest(
        @NotNull(message = "上下架状态不能为空")
        PublishStatus publishStatus) {
}
