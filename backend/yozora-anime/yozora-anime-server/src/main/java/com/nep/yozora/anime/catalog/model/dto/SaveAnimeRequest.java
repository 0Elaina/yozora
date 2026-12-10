package com.nep.yozora.anime.catalog.model.dto;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

import com.nep.yozora.anime.catalog.model.enums.AnimeRegion;
import com.nep.yozora.anime.catalog.model.enums.AnimeSeason;
import com.nep.yozora.anime.catalog.model.enums.BroadcastStatus;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 管理端新增与编辑番剧请求
 */
public record SaveAnimeRequest(
        @NotBlank(message = "番剧标题不能为空")
        @Size(max = 120, message = "番剧标题长度不能超过 120 个字符")
        String title,

        @Size(max = 120, message = "番剧原名长度不能超过 120 个字符")
        String originalTitle,

        @Size(max = 20, message = "番剧别名最多填写 20 个")
        List<@NotBlank(message = "别名不能为空") @Size(max = 120, message = "单个别名长度不能超过 120 个字符") String> aliases,

        @Size(max = 2000, message = "番剧简介长度不能超过 2000 个字符")
        String summary,

        @NotNull(message = "所属分类不能为空")
        @Positive(message = "分类 ID 必须为正整数")
        Long categoryId,

        @Size(max = 20, message = "单部番剧最多关联 20 个标签")
        List<@NotNull(message = "标签 ID 不能为空") @Positive(message = "标签 ID 必须为正整数") Long> tagIds,

        @Positive(message = "封面文件 ID 必须为正整数")
        Long coverFileId,

        @Positive(message = "头图文件 ID 必须为正整数")
        Long bannerFileId,

        @Size(max = 64, message = "制作公司长度不能超过 64 个字符")
        String studio,

        AnimeRegion region,

        LocalDate releaseDate,

        @Min(value = 1900, message = "首播年份不能早于 1900")
        @Max(value = 2100, message = "首播年份不能晚于 2100")
        Integer releaseYear,

        AnimeSeason releaseSeason,

        DayOfWeek broadcastWeekday,

        @Min(value = 1, message = "总集数必须大于 0")
        @Max(value = 9999, message = "总集数不能超过 9999")
        Integer totalEpisodes,

        @NotNull(message = "连载放送状态不能为空")
        BroadcastStatus broadcastStatus) {
}
