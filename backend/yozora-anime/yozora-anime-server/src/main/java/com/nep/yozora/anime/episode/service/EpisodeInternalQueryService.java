package com.nep.yozora.anime.episode.service;

import java.util.List;

import com.nep.yozora.anime.api.model.dto.EpisodeInternalSummaryDTO;

public interface EpisodeInternalQueryService {
    EpisodeInternalSummaryDTO getInternalEpisode(Long episodeId);

    List<EpisodeInternalSummaryDTO> batchGetInternalEpisodes(List<Long> episodeIds);
}
