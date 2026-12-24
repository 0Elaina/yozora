package com.nep.yozora.anime.catalog.service.impl;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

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
import com.nep.yozora.anime.catalog.model.dto.UpdateAnimePublishStatusRequest;
import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.anime.catalog.model.enums.PublishStatus;
import com.nep.yozora.anime.common.mq.AnimeEventPublisher;
import com.nep.yozora.anime.episode.service.EpisodeLifecycleService;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.redis.helper.RedisHelper;

@ExtendWith(MockitoExtension.class)
class AnimePublishServiceImplTest {

    @Mock
    private AnimeMapper animeMapper;
    @Mock
    private RedisHelper redisHelper;
    @Mock
    private EpisodeLifecycleService episodeLifecycleService;
    @Mock
    private AnimeEventPublisher animeEventPublisher;
    @Mock
    private TransactionTemplate transactionTemplate;

    private AnimePublishServiceImpl animePublishService;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Anime.class);
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        animePublishService = new AnimePublishServiceImpl(
                animeMapper, redisHelper, episodeLifecycleService, animeEventPublisher, transactionTemplate);
        lenient().when(transactionTemplate.execute(any())).thenAnswer(invocation -> {
            TransactionCallback<?> callback = invocation.getArgument(0);
            return callback.doInTransaction(null);
        });
    }

    @Test
    void publishRejectsDraftTargetStatus() {
        assertThatThrownBy(() -> animePublishService.updatePublishStatus(
                100L, new UpdateAnimePublishStatusRequest(PublishStatus.DRAFT)))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(AnimeApiCode.ANIME_PUBLISH_STATUS_INVALID);
        verify(animeMapper, never()).update(eq(null), any());
    }

    @Test
    void publishRequiresCoverBeforeGoingOnline() {
        Anime draftWithoutCover = buildAnime(100L, PublishStatus.DRAFT, null, null);
        when(animeMapper.selectActiveByIdsForUpdate(List.of(100L))).thenReturn(List.of(draftWithoutCover));

        assertThatThrownBy(() -> animePublishService.updatePublishStatus(
                100L, new UpdateAnimePublishStatusRequest(PublishStatus.PUBLISHED)))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(AnimeApiCode.ANIME_COVER_REQUIRED);
        verify(animeMapper, never()).update(eq(null), any());
        verify(animeEventPublisher, never()).publishAnimeChanged(any());
    }

    @Test
    void publishAllowsAnimeWithLegacyCoverObjectKeyInsideLock() {
        Anime draftWithLegacyCover = buildAnime(100L, PublishStatus.DRAFT, null, "images/legacy-cover.png");
        when(animeMapper.selectActiveByIdsForUpdate(List.of(100L))).thenReturn(List.of(draftWithLegacyCover));
        when(animeMapper.update(eq(null), any())).thenReturn(1);

        animePublishService.updatePublishStatus(
                100L, new UpdateAnimePublishStatusRequest(PublishStatus.PUBLISHED));

        verify(animeEventPublisher).publishAnimeChanged(List.of(100L));
    }

    @Test
    void offlinePublishesOutboxInTransactionBeforeCacheEviction() {
        Anime published = buildAnime(100L, PublishStatus.PUBLISHED, 10L, "images/cover.png");
        when(animeMapper.selectActiveByIdsForUpdate(List.of(100L))).thenReturn(List.of(published));
        when(animeMapper.update(eq(null), any())).thenReturn(1);
        doThrow(new RuntimeException("redis down")).when(redisHelper).delete(any(List.class));

        assertThatThrownBy(() -> animePublishService.updatePublishStatus(
                100L, new UpdateAnimePublishStatusRequest(PublishStatus.OFFLINE)))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("redis down");
        verify(animeEventPublisher).publishAnimeChanged(List.of(100L));
    }

    @Test
    void offlineEvictsEpisodeCachesAndPublishesChangeEvent() {
        Anime published = buildAnime(100L, PublishStatus.PUBLISHED, 10L, "images/cover.png");
        when(animeMapper.selectActiveByIdsForUpdate(List.of(100L))).thenReturn(List.of(published));
        when(animeMapper.update(eq(null), any())).thenReturn(1);

        animePublishService.updatePublishStatus(
                100L, new UpdateAnimePublishStatusRequest(PublishStatus.OFFLINE));

        verify(episodeLifecycleService).evictPublicCachesForOfflineAnimes(List.of(100L));
        verify(animeEventPublisher).publishAnimeChanged(List.of(100L));
    }

    private static Anime buildAnime(Long id, PublishStatus status, Long coverFileId, String coverObjectKey) {
        Anime anime = new Anime();
        anime.setId(id);
        anime.setPublishStatus(status);
        anime.setCoverFileId(coverFileId);
        anime.setCoverObjectKey(coverObjectKey);
        return anime;
    }
}
