package com.nep.yozora.anime.episode.model.vo;

import java.util.List;

/**
 * 管理端批量新增分集结果摘要
 */
public record BatchCreateEpisodesVO(
        int createdCount,
        List<SkippedEpisodeVO> skippedItems) {
}
