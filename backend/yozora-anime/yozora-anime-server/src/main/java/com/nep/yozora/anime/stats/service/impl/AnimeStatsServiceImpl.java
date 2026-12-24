package com.nep.yozora.anime.stats.service.impl;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.nep.yozora.anime.stats.mapper.AnimeStatsMapper;
import com.nep.yozora.anime.stats.model.dto.AnimeAuxStatsSummary;
import com.nep.yozora.anime.stats.model.dto.AnimeCatalogStatsSummary;
import com.nep.yozora.anime.stats.model.dto.AnimeEpisodeStatsSummary;
import com.nep.yozora.anime.stats.model.dto.AnimeVideoStatsSummary;
import com.nep.yozora.anime.stats.model.vo.AnimeStatsVO;
import com.nep.yozora.anime.stats.service.AnimeStatsService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AnimeStatsServiceImpl implements AnimeStatsService {

    private final AnimeStatsMapper animeStatsMapper;

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public AnimeStatsVO getAnimeStats() {
        AnimeCatalogStatsSummary catalog = animeStatsMapper.selectCatalogStats();
        AnimeEpisodeStatsSummary episodes = animeStatsMapper.selectEpisodeStats();
        AnimeVideoStatsSummary videos = animeStatsMapper.selectVideoStats();
        AnimeAuxStatsSummary aux = animeStatsMapper.selectAuxStats();

        AnimeCatalogStatsSummary safeCatalog = catalog != null ? catalog : AnimeCatalogStatsSummary.empty();
        AnimeEpisodeStatsSummary safeEpisodes = episodes != null ? episodes : AnimeEpisodeStatsSummary.empty();
        AnimeVideoStatsSummary safeVideos = videos != null ? videos : AnimeVideoStatsSummary.empty();
        AnimeAuxStatsSummary safeAux = aux != null ? aux : AnimeAuxStatsSummary.empty();

        return new AnimeStatsVO(
                safeCatalog.totalAnimes(),
                safeCatalog.publishedAnimes(),
                safeCatalog.draftAnimes(),
                safeCatalog.offlineAnimes(),
                safeCatalog.airingAnimes(),
                safeEpisodes.totalEpisodes(),
                safeEpisodes.publishedEpisodes(),
                safeEpisodes.playableEpisodes(),
                safeVideos.processingVideos(),
                safeVideos.failedVideos(),
                safeAux.totalCategories(),
                safeAux.totalTags(),
                safeAux.linkedExternalAnimes(),
                safeAux.failedExternalSyncs());
    }
}
