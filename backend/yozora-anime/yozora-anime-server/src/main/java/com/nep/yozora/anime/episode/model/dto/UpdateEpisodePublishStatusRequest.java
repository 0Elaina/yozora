package com.nep.yozora.anime.episode.model.dto;

import com.nep.yozora.anime.episode.model.enums.EpisodePublishStatus;

import jakarta.validation.constraints.NotNull;

/**
 * 管理端更新单个分集上下架状态请求
 */
public record UpdateEpisodePublishStatusRequest(
        @NotNull(message = "上下架状态不能为空")
        EpisodePublishStatus publishStatus) {
}
