package com.nep.yozora.anime.episode.model.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record BindEpisodeVideoRequest(
        @NotNull(message = "视频源文件 ID 不能为空") @Positive(message = "视频源文件 ID 必须为正数") Long sourceFileId) {

}
