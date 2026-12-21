package com.nep.yozora.anime.sync.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.nep.yozora.anime.api.model.enums.EpisodeType;
import com.nep.yozora.anime.episode.mapper.EpisodeMapper;
import com.nep.yozora.anime.episode.mapper.model.EpisodeSyncMetadataItem;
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
    @SuppressWarnings("unchecked")
    void locksEpisodesAndUpdatesScopedMetadataWhileSkippingBoundNumberConflict() {
        // 第1话：未绑定外源的手工分集，允许按编号回退匹配并补写映射；同时验证 OVERWRITE_METADATA 可将原名写回 null
        Episode manualEp1 = new Episode();
        manualEp1.setId(501L);
        manualEp1.setAnimeId(1001L);
        manualEp1.setEpisodeType(EpisodeType.MAIN);
        manualEp1.setEpisodeNumber("1");
        manualEp1.setTitle("手工精修第1话");
        manualEp1.setOriginalTitle("旧日文原名");
        manualEp1.setActiveVideoId(777L);
        manualEp1.setPublishStatus(EpisodePublishStatus.PUBLISHED);

        // 第2话：已绑定旧外部 ID bgm-ep-2-old，若外部新分集 bgm-ep-2-new 复用编号 "2" 必须跳过保护
        Episode boundEp2 = new Episode();
        boundEp2.setId(502L);
        boundEp2.setAnimeId(1001L);
        boundEp2.setEpisodeType(EpisodeType.MAIN);
        boundEp2.setEpisodeNumber("2");
        boundEp2.setTitle("原有第2话不可被冲突覆盖");
        boundEp2.setPublishStatus(EpisodePublishStatus.PUBLISHED);

        EpisodeExternalMapping ep2Mapping = new EpisodeExternalMapping();
        ep2Mapping.setAnimeId(1001L);
        ep2Mapping.setEpisodeId(502L);
        ep2Mapping.setSource(ExternalSource.BANGUMI);
        ep2Mapping.setExternalEpisodeId("bgm-ep-2-old");

        when(episodeMapper.selectActiveByAnimeIdForUpdate(1001L)).thenReturn(List.of(manualEp1, boundEp2));
        when(mappingMapper.selectList(any())).thenReturn(List.of(ep2Mapping), List.of(ep2Mapping));

        List<ExternalEpisodeDetail> external = List.of(
                ExternalEpisodeDetail.builder()
                        .externalEpisodeId("bgm-ep-1").episodeType(EpisodeType.MAIN).episodeNumber("1")
                        .title("外部标题1").originalTitle(null).summary("补齐简介")
                        .airDate(LocalDate.of(2023, 9, 29)).sortOrder(10).build(),
                ExternalEpisodeDetail.builder()
                        .externalEpisodeId("bgm-ep-2-new").episodeType(EpisodeType.MAIN).episodeNumber("2")
                        .title("冲突标题2").summary("冲突简介").airDate(LocalDate.of(2023, 10, 6)).sortOrder(20).build(),
                ExternalEpisodeDetail.builder()
                        .externalEpisodeId("bgm-ep-3").episodeType(EpisodeType.MAIN).episodeNumber("3")
                        .title("新增第3话").airDate(LocalDate.of(2023, 10, 13)).sortOrder(30).build());

        SyncEpisodeApplier.EpisodeSyncOutcome outcome = applier.applyEpisodes(
                1001L, ExternalSource.BANGUMI, external, SyncMode.OVERWRITE_METADATA);

        // 新增第3话，更新第1话；第2话因外部 ID 身份冲突被保护跳过
        assertThat(outcome.added()).isEqualTo(1);
        assertThat(outcome.updated()).isEqualTo(1);
        assertThat(outcome.updatedPublishedEpisodeIds()).containsExactly(501L);
        assertThat(boundEp2.getTitle()).isEqualTo("原有第2话不可被冲突覆盖");

        ArgumentCaptor<Collection<Episode>> insertCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(episodeMapper).insert(insertCaptor.capture());
        assertThat(insertCaptor.getValue()).hasSize(1);

        ArgumentCaptor<Collection<EpisodeExternalMapping>> mappingCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(mappingMapper).insert(mappingCaptor.capture());
        assertThat(mappingCaptor.getValue()).hasSize(2);

        ArgumentCaptor<List<EpisodeSyncMetadataItem>> updateCaptor = ArgumentCaptor.forClass(List.class);
        verify(episodeMapper).batchUpdateSyncedMetadata(eq(1001L), updateCaptor.capture(), any());
        assertThat(updateCaptor.getValue()).containsExactly(
                new EpisodeSyncMetadataItem(501L, "外部标题1", null, "补齐简介", LocalDate.of(2023, 9, 29)));
        verify(episodeMapper, never()).updateById(any(Collection.class));
    }
}
