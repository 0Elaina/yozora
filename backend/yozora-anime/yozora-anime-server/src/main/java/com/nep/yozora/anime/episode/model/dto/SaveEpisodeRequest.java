package com.nep.yozora.anime.episode.model.dto;

import java.time.LocalDate;

import com.nep.yozora.anime.episode.constants.EpisodeConstants;
import com.nep.yozora.anime.api.model.enums.EpisodeType;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 管理端新增与编辑分集请求
 */
public record SaveEpisodeRequest(
        @NotNull(message = "分集类型不能为空")
        EpisodeType episodeType,

        @NotBlank(message = "分集编号不能为空")
        @Size(max = EpisodeConstants.MAX_EPISODE_NUMBER_LENGTH, message = "分集编号长度不能超过 16 个字符")
        String episodeNumber,

        @Size(max = EpisodeConstants.MAX_TITLE_LENGTH, message = "分集标题长度不能超过 120 个字符")
        String title,

        @Size(max = EpisodeConstants.MAX_ORIGINAL_TITLE_LENGTH, message = "分集原名长度不能超过 120 个字符")
        String originalTitle,

        @Size(max = EpisodeConstants.MAX_SUMMARY_LENGTH, message = "分集简介长度不能超过 1000 个字符")
        String summary,

        LocalDate airDate,

        @Min(value = EpisodeConstants.MIN_SORT_ORDER, message = "排序权重不能小于 0")
        @Max(value = EpisodeConstants.MAX_SORT_ORDER, message = "排序权重不能超过 99999")
        Integer sortOrder) {
}
