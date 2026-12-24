package com.nep.yozora.anime.episode.model.dto;

import com.nep.yozora.anime.episode.model.enums.EpisodeVideoStatus;
import com.nep.yozora.common.core.request.PageQuery;

import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;

/**
 * 管理端全局分集视频转码列表查询参数
 */
@Getter
@Setter
public class EpisodeVideoManageQuery extends PageQuery {

    private EpisodeVideoStatus status;

    @Positive(message = "番剧 ID 必须大于 0")
    private Long animeId;

    @Positive(message = "分集 ID 必须大于 0")
    private Long episodeId;
}
