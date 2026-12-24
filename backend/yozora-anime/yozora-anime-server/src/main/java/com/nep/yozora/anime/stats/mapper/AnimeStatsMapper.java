package com.nep.yozora.anime.stats.mapper;

import org.apache.ibatis.annotations.Mapper;

import com.nep.yozora.anime.stats.model.dto.AnimeAuxStatsSummary;
import com.nep.yozora.anime.stats.model.dto.AnimeCatalogStatsSummary;
import com.nep.yozora.anime.stats.model.dto.AnimeEpisodeStatsSummary;
import com.nep.yozora.anime.stats.model.dto.AnimeVideoStatsSummary;

@Mapper
public interface AnimeStatsMapper {

    AnimeCatalogStatsSummary selectCatalogStats();

    AnimeEpisodeStatsSummary selectEpisodeStats();

    AnimeVideoStatsSummary selectVideoStats();

    AnimeAuxStatsSummary selectAuxStats();
}
