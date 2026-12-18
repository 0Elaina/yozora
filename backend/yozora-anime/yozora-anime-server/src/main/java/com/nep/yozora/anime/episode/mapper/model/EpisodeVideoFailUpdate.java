package com.nep.yozora.anime.episode.mapper.model;

import java.time.OffsetDateTime;

/**
 * 批量回写分集视频转码失败状态的更新项
 */
public record EpisodeVideoFailUpdate(
        Long videoId,
        String errorMessage,
        OffsetDateTime finishedAt) {
}
