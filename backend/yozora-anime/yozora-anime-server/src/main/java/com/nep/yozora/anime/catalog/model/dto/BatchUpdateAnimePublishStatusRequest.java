package com.nep.yozora.anime.catalog.model.dto;

import java.util.List;

import com.nep.yozora.anime.catalog.model.enums.PublishStatus;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 管理端批量更新番剧上下架状态请求
 */
public record BatchUpdateAnimePublishStatusRequest(
        @NotEmpty(message = "番剧 ID 列表不能为空")
        @Size(max = 100, message = "单次最多操作 100 部番剧")
        List<@NotNull(message = "番剧 ID 不能为空") @Positive(message = "番剧 ID 必须为正整数") Long> animeIds,

        @NotNull(message = "上下架状态不能为空")
        PublishStatus publishStatus) {
}
