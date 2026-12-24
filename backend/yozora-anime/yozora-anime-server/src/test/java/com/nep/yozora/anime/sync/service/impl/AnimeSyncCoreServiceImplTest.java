package com.nep.yozora.anime.sync.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.nep.yozora.anime.api.constants.AnimeApiCode;
import com.nep.yozora.anime.api.model.enums.BroadcastStatus;
import com.nep.yozora.anime.catalog.mapper.AnimeMapper;
import com.nep.yozora.anime.catalog.mapper.AnimeTagMapper;
import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.anime.catalog.model.enums.PublishStatus;
import com.nep.yozora.anime.common.config.properties.AnimeSyncProperties;
import com.nep.yozora.anime.common.mq.AnimeEventPublisher;
import com.nep.yozora.anime.episode.support.EpisodeCacheHelper;
import com.nep.yozora.anime.sync.mapper.AnimeExternalMappingMapper;
import com.nep.yozora.anime.sync.model.dto.SyncAnimeRequest;
import com.nep.yozora.anime.sync.model.entity.AnimeExternalMapping;
import com.nep.yozora.anime.sync.model.enums.ExternalSource;
import com.nep.yozora.anime.sync.model.enums.SyncMode;
import com.nep.yozora.anime.sync.model.vo.AnimeSyncResultVO;
import com.nep.yozora.anime.sync.provider.AnimeSourceProvider;
import com.nep.yozora.anime.sync.provider.AnimeSourceProviderRegistry;
import com.nep.yozora.anime.sync.provider.model.ExternalAnimeDetail;
import com.nep.yozora.anime.sync.provider.model.ExternalEpisodePage;
import com.nep.yozora.anime.sync.support.SyncCoverImporter;
import com.nep.yozora.anime.sync.support.SyncEpisodeApplier;
import com.nep.yozora.anime.sync.support.SyncTaxonomyResolver;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.redis.helper.RedisHelper;
import com.nep.yozora.file.api.helper.FileCleanupOutboxHelper;

@ExtendWith(MockitoExtension.class)
class AnimeSyncCoreServiceImplTest {

    @Mock
    private AnimeSourceProviderRegistry providerRegistry;
    @Mock
    private AnimeSourceProvider provider;
    @Mock
    private AnimeExternalMappingMapper mappingMapper;
    @Mock
    private AnimeMapper animeMapper;
    @Mock
    private AnimeTagMapper animeTagMapper;
    @Mock
    private SyncTaxonomyResolver taxonomyResolver;
    @Mock
    private SyncCoverImporter coverImporter;
    @Mock
    private SyncEpisodeApplier episodeApplier;
    @Mock
    private TransactionTemplate transactionTemplate;
    @Mock
    private FileCleanupOutboxHelper fileCleanupOutboxHelper;
    @Mock
    private RedisHelper redisHelper;
    @Mock
    private RedissonClient redissonClient;
    @Mock
    private RLock syncLock;
    @Mock
    private EpisodeCacheHelper episodeCacheHelper;
    @Mock
    private AnimeEventPublisher animeEventPublisher;

    private AnimeSyncCoreServiceImpl syncCoreService;

    @BeforeAll
    static void initMybatisMeta() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, Anime.class);
        TableInfoHelper.initTableInfo(assistant, AnimeExternalMapping.class);
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() throws Exception {
        AnimeSyncProperties props = new AnimeSyncProperties(
                null, null, 2000, 200, 8, Duration.ofMillis(10), "tv", Map.of());
        syncCoreService = new AnimeSyncCoreServiceImpl(
                providerRegistry, mappingMapper, animeMapper, animeTagMapper,
                taxonomyResolver, coverImporter, episodeApplier, transactionTemplate,
                fileCleanupOutboxHelper, redisHelper, redissonClient,
                episodeCacheHelper, animeEventPublisher, props);
        lenient().when(redissonClient.getLock(anyString())).thenReturn(syncLock);
        lenient().when(syncLock.tryLock(0, TimeUnit.SECONDS)).thenReturn(true);
        lenient().when(transactionTemplate.execute(any())).thenAnswer(inv -> {
            TransactionCallback<?> cb = inv.getArgument(0);
            return cb.doInTransaction(null);
        });
        lenient().when(fileCleanupOutboxHelper.executeWithRollbackCompensation(any(), any(), any(), any()))
                .thenAnswer(inv -> {
                    Supplier<?> action = inv.getArgument(3);
                    return action.get();
                });
        lenient().when(providerRegistry.getRequired(ExternalSource.BANGUMI)).thenReturn(provider);
    }

    @Test
    void syncMergesAgainstLockedLatestAnimeAndCleansUnusedPrefetchedCover() {
        // 事务外快照无封面、旧标题；远端拉取期间管理员并发修改了标题并手动上传了封面 888L
        Anime staleSnapshot = new Anime();
        staleSnapshot.setId(10L);
        staleSnapshot.setTitle("旧标题");
        staleSnapshot.setCoverFileId(null);
        staleSnapshot.setBroadcastStatus(BroadcastStatus.AIRING);
        staleSnapshot.setPublishStatus(PublishStatus.DRAFT);

        Anime lockedLatest = new Anime();
        lockedLatest.setId(10L);
        lockedLatest.setTitle("管理员并发精修标题");
        lockedLatest.setCoverFileId(888L);
        lockedLatest.setCoverObjectKey("images/admin-manual.jpg");
        lockedLatest.setBroadcastStatus(BroadcastStatus.AIRING);
        lockedLatest.setPublishStatus(PublishStatus.DRAFT);

        AnimeExternalMapping mapping = new AnimeExternalMapping();
        mapping.setId(20L);
        mapping.setAnimeId(10L);
        mapping.setSource(ExternalSource.BANGUMI);
        mapping.setExternalId("400602");

        ExternalAnimeDetail detail = ExternalAnimeDetail.builder()
                .externalId("400602")
                .externalUrl("https://bgm.tv/subject/400602")
                .title("外部标题")
                .coverUrl("https://lain.bgm.tv/pic/cover/l/test.jpg")
                .build();

        when(animeMapper.selectOne(any())).thenReturn(staleSnapshot, lockedLatest);
        when(mappingMapper.selectOne(any())).thenReturn(mapping);
        when(mappingMapper.selectByIdForUpdate(20L)).thenReturn(mapping);
        when(provider.getSubjectDetail("400602")).thenReturn(detail);
        when(provider.getEpisodes("400602", 2000)).thenReturn(new ExternalEpisodePage(List.of(), 0, true));
        when(provider.resolveBroadcastStatus(eq(detail), any(), eq(BroadcastStatus.AIRING)))
                .thenReturn(BroadcastStatus.AIRING);
        when(coverImporter.importCoverSafely(detail.coverUrl(), 1L))
                .thenReturn(new SyncCoverImporter.CoverImportResult(999L, "images/prefetched.jpg", true, null));
        when(episodeApplier.applyEpisodes(eq(10L), eq(ExternalSource.BANGUMI), any(), eq(SyncMode.FILL_MISSING)))
                .thenReturn(SyncEpisodeApplier.EpisodeSyncOutcome.empty());

        AnimeSyncResultVO result = syncCoreService.syncAnime(
                10L, new SyncAnimeRequest(ExternalSource.BANGUMI, SyncMode.FILL_MISSING, true, false), 1L);

        assertThat(result.title()).isEqualTo("管理员并发精修标题");
        assertThat(result.coverImported()).isFalse();
        // 并发期间管理员已补封面，本次预拉未采用的临时封面 999L 必须在同事务内写入清理 Outbox
        verify(fileCleanupOutboxHelper).executeWithRollbackCompensation(
                eq(transactionTemplate), eq(List.of(999L)), eq("syncAnime:animeId=10,source=BANGUMI"), any());
        verify(fileCleanupOutboxHelper).publishFileIdInTransaction(999L);
    }

    @Test
    void syncAbortsWhenMappingReboundConcurrently() {
        Anime anime = new Anime();
        anime.setId(10L);
        anime.setTitle("旧标题");
        anime.setCoverFileId(100L);
        anime.setBroadcastStatus(BroadcastStatus.AIRING);

        AnimeExternalMapping precheckMapping = new AnimeExternalMapping();
        precheckMapping.setId(20L);
        precheckMapping.setAnimeId(10L);
        precheckMapping.setSource(ExternalSource.BANGUMI);
        precheckMapping.setExternalId("400602");

        AnimeExternalMapping reboundMapping = new AnimeExternalMapping();
        reboundMapping.setId(20L);
        reboundMapping.setAnimeId(10L);
        reboundMapping.setSource(ExternalSource.BANGUMI);
        reboundMapping.setExternalId("999999");

        ExternalAnimeDetail detail = ExternalAnimeDetail.builder()
                .externalId("400602")
                .title("旧外部标题")
                .build();

        when(animeMapper.selectOne(any())).thenReturn(anime, anime);
        when(mappingMapper.selectOne(any())).thenReturn(precheckMapping);
        when(mappingMapper.selectByIdForUpdate(20L)).thenReturn(reboundMapping);
        when(provider.getSubjectDetail("400602")).thenReturn(detail);
        when(provider.getEpisodes(eq("400602"), anyInt()))
                .thenReturn(new ExternalEpisodePage(List.of(), 0, true));

        assertThatThrownBy(() -> syncCoreService.syncAnime(
                10L, new SyncAnimeRequest(ExternalSource.BANGUMI, SyncMode.FILL_MISSING, true, false), 1L))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(AnimeApiCode.EXTERNAL_MAPPING_NOT_FOUND);
    }

    @Test
    void syncRejectsConcurrentExecutionOnSameAnime() throws Exception {
        when(syncLock.tryLock(0, TimeUnit.SECONDS)).thenReturn(false);

        assertThatThrownBy(() -> syncCoreService.syncAnime(
                10L, new SyncAnimeRequest(ExternalSource.BANGUMI, SyncMode.FILL_MISSING, true, false), 1L))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(ApiCode.CONFLICT);
    }

    @Test
    void syncReportsWarningWhenEpisodePaginationHitsSafetyCap() {
        Anime anime = new Anime();
        anime.setId(10L);
        anime.setTitle("超长篇");
        anime.setCoverFileId(100L);
        anime.setBroadcastStatus(BroadcastStatus.AIRING);
        anime.setPublishStatus(PublishStatus.DRAFT);

        AnimeExternalMapping mapping = new AnimeExternalMapping();
        mapping.setId(20L);
        mapping.setAnimeId(10L);
        mapping.setSource(ExternalSource.BANGUMI);
        mapping.setExternalId("400602");

        ExternalAnimeDetail detail = ExternalAnimeDetail.builder()
                .externalId("400602")
                .externalUrl("https://bgm.tv/subject/400602")
                .title("超长篇")
                .build();

        when(animeMapper.selectOne(any())).thenReturn(anime, anime);
        when(mappingMapper.selectOne(any())).thenReturn(mapping);
        when(mappingMapper.selectByIdForUpdate(20L)).thenReturn(mapping);
        when(provider.getSubjectDetail("400602")).thenReturn(detail);
        when(provider.getEpisodes("400602", 2000)).thenReturn(new ExternalEpisodePage(List.of(), 2500, false));
        when(provider.resolveBroadcastStatus(eq(detail), any(), eq(BroadcastStatus.AIRING)))
                .thenReturn(BroadcastStatus.AIRING);
        when(episodeApplier.applyEpisodes(eq(10L), eq(ExternalSource.BANGUMI), any(), eq(SyncMode.FILL_MISSING)))
                .thenReturn(SyncEpisodeApplier.EpisodeSyncOutcome.empty());

        AnimeSyncResultVO result = syncCoreService.syncAnime(
                10L, new SyncAnimeRequest(ExternalSource.BANGUMI, SyncMode.FILL_MISSING, true, false), 1L);

        assertThat(result.warning()).contains("超过单番同步上限(2000)");
    }
}
