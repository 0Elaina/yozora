package com.nep.yozora.interaction.stats.service;

import java.util.List;

import com.nep.yozora.interaction.api.model.dto.AnimeStatsInternalDTO;

public interface AnimeStatsInternalQueryService {

    List<AnimeStatsInternalDTO> batchGetAnimeStats(List<Long> animeIds);
}
