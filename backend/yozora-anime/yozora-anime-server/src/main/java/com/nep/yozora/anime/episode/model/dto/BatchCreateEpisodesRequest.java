package com.nep.yozora.anime.episode.model.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 管理端批量新增分集请求
 */
public record BatchCreateEpisodesRequest(
        @NotEmpty(message = "分集列表不能为空")
        @Size(max = 100, message = "单次最多批量新增 100 个分集")
        List<@NotNull(message = "分集条目不能为空") @Valid SaveEpisodeRequest> items) {
}
