package com.nep.yozora.anime.catalog.service.impl;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.nep.yozora.anime.api.model.enums.BroadcastStatus;
import com.nep.yozora.anime.catalog.mapper.AnimeMapper;
import com.nep.yozora.anime.catalog.mapper.AnimeTagMapper;
import com.nep.yozora.anime.catalog.model.dto.SaveAnimeRequest;
import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.anime.catalog.model.entity.AnimeTag;
import com.nep.yozora.anime.catalog.model.enums.PublishStatus;
import com.nep.yozora.anime.category.mapper.CategoryMapper;
import com.nep.yozora.anime.category.model.entity.Category;
import com.nep.yozora.anime.common.mq.AnimeEventPublisher;
import com.nep.yozora.anime.episode.service.EpisodeLifecycleService;
import com.nep.yozora.anime.tag.mapper.TagMapper;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.redis.helper.RedisHelper;
import com.nep.yozora.file.api.helper.FileAssetHelper;
import com.nep.yozora.file.api.helper.FileCleanupOutboxHelper;
import com.nep.yozora.file.api.model.dto.FileObjectDTO;

@ExtendWith(MockitoExtension.class)
class AnimeManageServiceImplTest {

    @Mock
    private AnimeMapper animeMapper;
    @Mock
    private AnimeTagMapper animeTagMapper;
    @Mock
    private CategoryMapper categoryMapper;
    @Mock
    private TagMapper tagMapper;
    @Mock
    private FileAssetHelper fileAssetHelper;
    @Mock
    private FileCleanupOutboxHelper fileCleanupOutboxHelper;
    @Mock
    private RedisHelper redisHelper;
    @Mock
    private TransactionTemplate transactionTemplate;
    @Mock
    private EpisodeLifecycleService episodeLifecycleService;
    @Mock
    private AnimeEventPublisher animeEventPublisher;
    @Mock
    private ApplicationEventPublisher applicationEventPublisher;

    private AnimeManageServiceImpl service;

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, Anime.class);
        TableInfoHelper.initTableInfo(assistant, AnimeTag.class);
        TableInfoHelper.initTableInfo(assistant, Category.class);
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        service = new AnimeManageServiceImpl(
                animeMapper,
                animeTagMapper,
                categoryMapper,
                tagMapper,
                fileAssetHelper,
                fileCleanupOutboxHelper,
                redisHelper,
                transactionTemplate,
                episodeLifecycleService,
                animeEventPublisher,
                applicationEventPublisher);
        lenient().when(transactionTemplate.execute(any())).thenAnswer(invocation -> {
            TransactionCallback<?> callback = invocation.getArgument(0);
            return callback.doInTransaction(null);
        });
        lenient().when(fileCleanupOutboxHelper.executeWithRollbackCompensation(any(), any(), any(), any()))
                .thenAnswer(invocation -> {
                    Supplier<?> action = invocation.getArgument(3);
                    return action.get();
                });
    }

    @Test
    void updateAnimePublishesObsoleteCoverCleanupAndChangeEventInsideTransaction() {
        Anime existing = new Anime();
        existing.setId(100L);
        existing.setCoverFileId(10L);
        existing.setCoverObjectKey("images/old-cover.png");
        existing.setPublishStatus(PublishStatus.PUBLISHED);

        when(animeMapper.selectOne(any())).thenReturn(existing);
        when(categoryMapper.exists(any())).thenReturn(true);
        when(fileAssetHelper.claimAssets(any(), any())).thenReturn(Map.of(
                20L, FileObjectDTO.builder().id(20L).objectKey("images/new-cover.png").build()));
        when(animeMapper.selectActiveByIdForUpdate(100L)).thenReturn(existing);

        SaveAnimeRequest request = new SaveAnimeRequest(
                "星夜巡航记", null, List.of(), null, 1L, List.of(),
                20L, null, null, null, null, null, null, null, null, BroadcastStatus.AIRING);

        service.updateAnime(100L, request);

        verify(fileCleanupOutboxHelper).publishFileIdsInTransaction(Set.of(10L));
        verify(animeEventPublisher).publishAnimeChanged(List.of(100L));
        verify(fileCleanupOutboxHelper).executeWithRollbackCompensation(
                eq(transactionTemplate), eq(Set.of(20L)), eq("updateAnime:animeId=100"), any());
    }

    @Test
    void updateAnimeDelegatesRollbackCompensationWhenConcurrentCoverChangeDetected() {
        Anime staleSnapshot = new Anime();
        staleSnapshot.setId(100L);
        staleSnapshot.setCoverFileId(10L);
        staleSnapshot.setBannerFileId(30L);
        staleSnapshot.setPublishStatus(PublishStatus.DRAFT);

        Anime lockedLatest = new Anime();
        lockedLatest.setId(100L);
        lockedLatest.setCoverFileId(99L);
        lockedLatest.setBannerFileId(30L);
        lockedLatest.setPublishStatus(PublishStatus.DRAFT);

        when(animeMapper.selectOne(any())).thenReturn(staleSnapshot);
        when(categoryMapper.exists(any())).thenReturn(true);
        when(fileAssetHelper.claimAssets(any(), any())).thenReturn(Map.of(
                40L, FileObjectDTO.builder().id(40L).objectKey("images/new-banner.png").build()));
        when(animeMapper.selectActiveByIdForUpdate(100L)).thenReturn(lockedLatest);

        SaveAnimeRequest request = new SaveAnimeRequest(
                "星夜巡航记", null, List.of(), null, 1L, List.of(),
                10L, 40L, null, null, null, null, null, null, null, BroadcastStatus.AIRING);

        assertThatThrownBy(() -> service.updateAnime(100L, request))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(ApiCode.CONFLICT);

        verify(fileCleanupOutboxHelper).executeWithRollbackCompensation(
                eq(transactionTemplate), eq(Set.of(40L)), eq("updateAnime:animeId=100"), any());
        verify(animeMapper, never()).update(eq(null), any());
    }

    @Test
    void updateAnimeAllowsClearingExistingBannerAndQueuesOldBannerCleanup() {
        Anime existing = new Anime();
        existing.setId(100L);
        existing.setCoverFileId(10L);
        existing.setCoverObjectKey("images/cover.png");
        existing.setBannerFileId(30L);
        existing.setBannerObjectKey("images/old-banner.png");
        existing.setPublishStatus(PublishStatus.PUBLISHED);

        when(animeMapper.selectOne(any())).thenReturn(existing);
        when(categoryMapper.exists(any())).thenReturn(true);
        when(fileAssetHelper.claimAssets(eq(List.of()), any())).thenReturn(Map.of());
        when(animeMapper.selectActiveByIdForUpdate(100L)).thenReturn(existing);

        SaveAnimeRequest request = new SaveAnimeRequest(
                "星夜巡航记", null, List.of(), null, 1L, List.of(),
                10L, null, null, null, null, null, null, null, null, BroadcastStatus.AIRING);

        service.updateAnime(100L, request);

        verify(animeMapper).update(eq(null), any());
        verify(fileCleanupOutboxHelper).publishFileIdsInTransaction(Set.of(30L));
        verify(animeEventPublisher).publishAnimeChanged(List.of(100L));
    }

    @Test
    void updateAnimeAllowsClearingCoverOnDraftAnimeAndQueuesOldCoverCleanup() {
        Anime draft = new Anime();
        draft.setId(102L);
        draft.setCoverFileId(15L);
        draft.setCoverObjectKey("images/draft-cover.png");
        draft.setPublishStatus(PublishStatus.DRAFT);

        when(animeMapper.selectOne(any())).thenReturn(draft);
        when(categoryMapper.exists(any())).thenReturn(true);
        when(fileAssetHelper.claimAssets(eq(List.of()), any())).thenReturn(Map.of());
        when(animeMapper.selectActiveByIdForUpdate(102L)).thenReturn(draft);

        SaveAnimeRequest request = new SaveAnimeRequest(
                "草稿番剧", null, List.of(), null, 1L, List.of(),
                null, null, null, null, null, null, null, null, null, BroadcastStatus.UPCOMING);

        service.updateAnime(102L, request);

        verify(animeMapper).update(eq(null), any());
        verify(fileCleanupOutboxHelper).publishFileIdsInTransaction(Set.of(15L));
        verify(animeEventPublisher, never()).publishAnimeChanged(any());
    }

    @Test
    void deleteAnimeLocksRowsAndPublishesImageCleanupInTransaction() {
        Anime draft = new Anime();
        draft.setId(101L);
        draft.setCoverFileId(11L);
        draft.setBannerFileId(12L);
        draft.setPublishStatus(PublishStatus.DRAFT);

        when(animeMapper.selectActiveByIdsForUpdate(List.of(101L))).thenReturn(List.of(draft));
        when(episodeLifecycleService.cascadeDeleteByAnimeIds(eq(List.of(101L)), any())).thenReturn(List.of());

        service.deleteAnime(101L);

        verify(fileCleanupOutboxHelper).publishFileIdsInTransaction(Set.of(11L, 12L));
    }
}
