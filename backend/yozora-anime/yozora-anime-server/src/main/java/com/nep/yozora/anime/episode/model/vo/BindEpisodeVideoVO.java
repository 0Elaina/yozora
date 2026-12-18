package com.nep.yozora.anime.episode.model.vo;

import lombok.Builder;

@Builder
public record BindEpisodeVideoVO(
        String videoId,
        String jobId) {

}
