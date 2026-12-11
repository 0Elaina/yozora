package com.nep.yozora.anime.episode.mapper.model;

import com.nep.yozora.anime.episode.model.enums.EpisodeType;

/**
 * 分集类型与小写编号联合查重键
 */
public record EpisodeNumberKey(
        EpisodeType episodeType,
        String episodeNumber) {
}
