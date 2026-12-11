package com.nep.yozora.anime.episode.model.vo;

import com.nep.yozora.anime.episode.model.enums.EpisodeType;

/**
 * 批量新增分集时因重复被跳过的条目
 */
public record SkippedEpisodeVO(
        EpisodeType episodeType,
        String episodeNumber) {
}
