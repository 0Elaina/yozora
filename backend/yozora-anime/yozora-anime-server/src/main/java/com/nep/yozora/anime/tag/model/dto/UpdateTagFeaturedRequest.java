package com.nep.yozora.anime.tag.model.dto;

import jakarta.validation.constraints.NotNull;

/**
 * 管理端更新单个标签推荐标记请求
 */
public record UpdateTagFeaturedRequest(
        @NotNull(message = "推荐标记不能为空")
        Boolean featured) {
}
