package com.nep.yozora.anime.sync.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.nep.yozora.anime.api.model.enums.EpisodeType;
import com.nep.yozora.anime.episode.mapper.EpisodeMapper;
import com.nep.yozora.anime.episode.model.entity.Episode;
import com.nep.yozora.anime.episode.model.enums.EpisodePublishStatus;
import com.nep.yozora.anime.sync.mapper.EpisodeExternalMappingMapper;
import com.nep.yozora.anime.sync.model.entity.EpisodeExternalMapping;
import com.nep.yozora.anime.sync.model.enums.ExternalSource;
import com.nep.yozora.anime.sync.model.enums.SyncMode;
import com.nep.yozora.anime.sync.provider.model.ExternalEpisodeDetail;

@ExtendWith(MockitoExtension.class)
class SyncEpisodeApplierTest {

    @Mock
    private EpisodeMapper episodeMapper;

    @Mock
    private EpisodeExternalMappingMapper mappingMapper;

    private SyncEpisodeApplier applier;

    @BeforeAll
    static void initMybatisMeta() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, Episode.class);
        TableInfoHelper.initTableInfo(assistant, EpisodeExternalMapping.class);
    }

    @BeforeEach
    void setUp() {
        applier = new SyncEpisodeApplier(episodeMapper, mappingMapper);
    }

    @Test
    void addsNewDraftEpisodesAndBackfillsMappingForManuallyCreatedEpisode() {
        Episode manualEp1 = new Episode();
        manualEp1.setId(501L);
        manualEp1.setAnimeId(1001L);
        manualEp1.setEpisodeType(EpisodeType.MAIN);
        manualEp1.setEpisodeNumber("1");
        manualEp1.setTitle("手工精修第1话");
        manualEp1.setPublishStatus(EpisodePublishStatus.PUBLISHED);

        when(episodeMapper.selectList(any())).thenReturn(List.of(manualEp1));
        when(mappingMapper.selectList(any())).thenReturn(List.of());

        AtomicLong epSeq = new AtomicLong(600L);
        when(episodeMapper.insert(any(Episode.class))).thenAnswer(inv -> {
            Episode ep = inv.getArgument(0);
            ep.setId(epSeq.incrementAndGet());
            return 1;
        });

        List<ExternalEpisodeDetail> external = List.of(
                ExternalEpisodeDetail.builder()
                        .externalEpisodeId("bgm-ep-1").episodeType(EpisodeType.MAIN).episodeNumber("1")
                        .title("外部标题1").summary("补齐简介").airDate(LocalDate.of(2023, 9, 29)).sortOrder(10).build(),
                ExternalEpisodeDetail.builder()
                        .externalEpisodeId("bgm-ep-2").episodeType(EpisodeType.MAIN).episodeNumber("2")
                        .title("外部标题2").airDate(LocalDate.of(2023, 10, 6)).sortOrder(20).build());

        SyncEpisodeApplier.EpisodeSyncOutcome outcome = applier.applyEpisodes(
                1001L, ExternalSource.BANGUMI, external, SyncMode.FILL_MISSING);

        assertThat(outcome.added()).isEqualTo(1);
        assertThat(outcome.updated()).isEqualTo(1);
        assertThat(outcome.updatedPublishedEpisodeIds()).containsExactly(501L);
        // 第1话手工标题受 FILL_MISSING 保护不被覆写，空简介被补齐
        assertThat(manualEp1.getTitle()).isEqualTo("手工精修第1话");
        assertThat(manualEp1.getSummary()).isEqualTo("补齐简介");
        // 第1话补写映射 + 第2话新增映射，共插入 2 条分集映射
        verify(mappingMapper, times(2)).insert(any(EpisodeExternalMapping.class));
    }
}
