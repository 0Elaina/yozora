package com.nep.yozora.anime.episode.model.dto;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 管理端批量逻辑删除分集请求
 */
public record BatchDeleteEpisodesRequest(
        @NotEmpty(message = "分集 ID 列表不能为空")
        @Size(max = 100, message = "单次最多删除 100 个分集")
        List<@NotNull(message = "分集 ID 不能为空") @Positive(message = "分集 ID 必须为正整数") Long> episodeIds) {
}
