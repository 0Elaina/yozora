package com.nep.yozora.anime.sync.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.nep.yozora.anime.api.constants.AnimeApiCode;
import com.nep.yozora.anime.catalog.mapper.AnimeMapper;
import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.anime.sync.mapper.AnimeExternalMappingMapper;
import com.nep.yozora.anime.sync.mapper.EpisodeExternalMappingMapper;
import com.nep.yozora.anime.sync.model.dto.UpdateExternalAutoSyncRequest;
import com.nep.yozora.anime.sync.model.entity.AnimeExternalMapping;
import com.nep.yozora.anime.sync.model.enums.ExternalSource;
import com.nep.yozora.anime.sync.model.vo.AnimeExternalMappingVO;
import com.nep.yozora.anime.sync.provider.AnimeSourceProvider;
import com.nep.yozora.anime.sync.provider.AnimeSourceProviderRegistry;
import com.nep.yozora.common.core.exception.BusinessException;

@ExtendWith(MockitoExtension.class)
class AnimeExternalMappingServiceImplTest {

    @Mock
    private AnimeSourceProviderRegistry providerRegistry;
    @Mock
    private AnimeSourceProvider provider;
    @Mock
    private AnimeExternalMappingMapper animeExternalMappingMapper;
    @Mock
    private EpisodeExternalMappingMapper episodeExternalMappingMapper;
    @Mock
    private AnimeMapper animeMapper;
    @Mock
    private TransactionTemplate transactionTemplate;

    private AnimeExternalMappingServiceImpl service;

    @BeforeAll
    static void initMybatisMeta() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");
        TableInfoHelper.initTableInfo(assistant, Anime.class);
        TableInfoHelper.initTableInfo(assistant, AnimeExternalMapping.class);
    }

    @BeforeEach
    void setUp() {
        service = new AnimeExternalMappingServiceImpl(
                providerRegistry,
                animeExternalMappingMapper,
                episodeExternalMappingMapper,
                animeMapper,
                transactionTemplate);

        when(providerRegistry.getRequired(ExternalSource.BANGUMI)).thenReturn(provider);
        when(provider.normalizeExternalId("400602")).thenReturn("400602");
        when(transactionTemplate.execute(any())).thenAnswer(inv -> {
            TransactionCallback<?> callback = inv.getArgument(0);
            return callback.doInTransaction(null);
        });
    }

    @Test
    void updateAutoSyncShouldUpdateMatchedMappingWithoutTouchingEpisodes() {
        Anime locked = new Anime();
        locked.setId(100L);
        when(animeMapper.selectOne(any())).thenReturn(locked);
        when(animeExternalMappingMapper.update(isNull(), any())).thenReturn(1);

        AnimeExternalMapping current = new AnimeExternalMapping();
        current.setId(1L);
        current.setAnimeId(100L);
        current.setSource(ExternalSource.BANGUMI);
        current.setExternalId("400602");
        current.setExternalUrl("https://bgm.tv/subject/400602");
        current.setAutoSyncEnabled(false);
        when(animeExternalMappingMapper.selectOne(any())).thenReturn(current);

        AnimeExternalMappingVO vo = service.updateAutoSync(
                100L, new UpdateExternalAutoSyncRequest(ExternalSource.BANGUMI, "400602", false));

        assertThat(vo.externalId()).isEqualTo("400602");
        assertThat(vo.autoSyncEnabled()).isFalse();
        verify(animeExternalMappingMapper, never()).insert(any(AnimeExternalMapping.class));
        verify(episodeExternalMappingMapper, never()).delete(any());
    }

    @Test
    void updateAutoSyncShouldRejectWhenMappingChangedOrUnbound() {
        Anime locked = new Anime();
        locked.setId(100L);
        when(animeMapper.selectOne(any())).thenReturn(locked);
        when(animeExternalMappingMapper.update(isNull(), any())).thenReturn(0);

        assertThatThrownBy(() -> service.updateAutoSync(
                100L, new UpdateExternalAutoSyncRequest(ExternalSource.BANGUMI, "400602", false)))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getApiCode())
                        .isEqualTo(AnimeApiCode.EXTERNAL_MAPPING_NOT_FOUND));

        verify(animeExternalMappingMapper, never()).insert(any(AnimeExternalMapping.class));
        verify(episodeExternalMappingMapper, never()).delete(any());
    }
}
