package com.nep.yozora.anime.episode.model.dto;

import com.nep.yozora.anime.episode.model.enums.EpisodePublishStatus;
import com.nep.yozora.anime.episode.model.enums.EpisodeType;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class EpisodeManageQuery {
    private EpisodeType episodeType;
    private EpisodePublishStatus publishStatus;

    @Size(max = 100, message = "搜索关键词不能超过 100 个字符")
    private String keyword;
}
