package com.nep.yozora.anime.episode.model.dto;

import java.util.List;

import com.nep.yozora.anime.episode.model.enums.EpisodePublishStatus;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 管理端批量更新分集上下架状态请求
 */
public record BatchUpdateEpisodePublishStatusRequest(
        @NotEmpty(message = "分集 ID 列表不能为空")
        @Size(max = 100, message = "单次最多操作 100 个分集")
        List<@NotNull(message = "分集 ID 不能为空") @Positive(message = "分集 ID 必须为正整数") Long> episodeIds,

        @NotNull(message = "上下架状态不能为空")
        EpisodePublishStatus publishStatus) {
}
