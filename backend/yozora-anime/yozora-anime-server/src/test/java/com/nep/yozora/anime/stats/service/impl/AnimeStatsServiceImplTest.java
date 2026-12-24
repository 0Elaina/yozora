package com.nep.yozora.anime.stats.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.nep.yozora.anime.stats.mapper.AnimeStatsMapper;
import com.nep.yozora.anime.stats.model.dto.AnimeAuxStatsSummary;
import com.nep.yozora.anime.stats.model.dto.AnimeCatalogStatsSummary;
import com.nep.yozora.anime.stats.model.dto.AnimeEpisodeStatsSummary;
import com.nep.yozora.anime.stats.model.dto.AnimeVideoStatsSummary;
import com.nep.yozora.anime.stats.model.vo.AnimeStatsVO;

@ExtendWith(MockitoExtension.class)
class AnimeStatsServiceImplTest {

    @Mock
    private AnimeStatsMapper animeStatsMapper;

    private AnimeStatsServiceImpl animeStatsService;

    @BeforeEach
    void setUp() {
        animeStatsService = new AnimeStatsServiceImpl(animeStatsMapper);
    }

    @Test
    void combinesCatalogEpisodeVideoAndAuxiliaryStats() {
        when(animeStatsMapper.selectCatalogStats())
                .thenReturn(new AnimeCatalogStatsSummary(100L, 80L, 12L, 8L, 25L));
        when(animeStatsMapper.selectEpisodeStats())
                .thenReturn(new AnimeEpisodeStatsSummary(1200L, 1100L, 950L));
        when(animeStatsMapper.selectVideoStats())
                .thenReturn(new AnimeVideoStatsSummary(3L, 1L));
        when(animeStatsMapper.selectAuxStats())
                .thenReturn(new AnimeAuxStatsSummary(5L, 48L, 60L, 2L));

        AnimeStatsVO stats = animeStatsService.getAnimeStats();

        assertThat(stats.totalAnimes()).isEqualTo(100L);
        assertThat(stats.publishedAnimes()).isEqualTo(80L);
        assertThat(stats.draftAnimes()).isEqualTo(12L);
        assertThat(stats.offlineAnimes()).isEqualTo(8L);
        assertThat(stats.airingAnimes()).isEqualTo(25L);
        assertThat(stats.totalEpisodes()).isEqualTo(1200L);
        assertThat(stats.publishedEpisodes()).isEqualTo(1100L);
        assertThat(stats.playableEpisodes()).isEqualTo(950L);
        assertThat(stats.processingVideos()).isEqualTo(3L);
        assertThat(stats.failedVideos()).isEqualTo(1L);
        assertThat(stats.totalCategories()).isEqualTo(5L);
        assertThat(stats.totalTags()).isEqualTo(48L);
        assertThat(stats.linkedExternalAnimes()).isEqualTo(60L);
        assertThat(stats.failedExternalSyncs()).isEqualTo(2L);
    }
}
