package com.nep.yozora.anime.episode.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.function.Consumer;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.nep.yozora.anime.api.constants.AnimeApiCode;
import com.nep.yozora.anime.catalog.mapper.AnimeMapper;
import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.anime.episode.mapper.EpisodeMapper;
import com.nep.yozora.anime.episode.mapper.EpisodeVideoMapper;
import com.nep.yozora.anime.episode.model.dto.BindEpisodeVideoRequest;
import com.nep.yozora.anime.episode.model.entity.Episode;
import com.nep.yozora.anime.episode.model.entity.EpisodeVideo;
import com.nep.yozora.anime.episode.model.enums.EpisodePublishStatus;
import com.nep.yozora.anime.episode.model.enums.EpisodeVideoStatus;
import com.nep.yozora.anime.episode.model.vo.BindEpisodeVideoVO;
import com.nep.yozora.anime.episode.support.EpisodeCacheHelper;
import com.nep.yozora.anime.episode.support.EpisodeVideoOutboxHelper;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.file.api.helper.FileAssetHelper;
import com.nep.yozora.file.api.helper.FileCleanupOutboxHelper;
import com.nep.yozora.file.api.model.dto.FileObjectDTO;
import com.nep.yozora.file.api.model.enums.FileCategory;

@ExtendWith(MockitoExtension.class)
class EpisodeVideoManageServiceImplTest {

    @Mock
    private EpisodeCacheHelper episodeCacheHelper;
    @Mock
    private EpisodeMapper episodeMapper;
    @Mock
    private AnimeMapper animeMapper;
    @Mock
    private EpisodeVideoMapper episodeVideoMapper;
    @Mock
    private FileAssetHelper fileAssetHelper;
    @Mock
    private FileCleanupOutboxHelper fileCleanupOutboxHelper;
    @Mock
    private EpisodeVideoOutboxHelper episodeVideoOutboxHelper;
    @Mock
    private IdentifierGenerator identifierGenerator;
    @Mock
    private TransactionTemplate transactionTemplate;

    private EpisodeVideoManageServiceImpl service;

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, Anime.class);
        TableInfoHelper.initTableInfo(assistant, Episode.class);
        TableInfoHelper.initTableInfo(assistant, EpisodeVideo.class);
    }

    @BeforeEach
    void setUp() {
        service = new EpisodeVideoManageServiceImpl(
                episodeCacheHelper,
                episodeMapper,
                animeMapper,
                episodeVideoMapper,
                fileAssetHelper,
                fileCleanupOutboxHelper,
                episodeVideoOutboxHelper,
                identifierGenerator,
                transactionTemplate);
    }

    @Test
    void bindVideoRejectsWhenSourceFileAlreadyBoundToAnotherVersion() {
        Episode episode = buildEpisode(10L, 1L, null, EpisodePublishStatus.PUBLISHED);
        when(episodeMapper.selectOne(any())).thenReturn(episode);
        when(animeMapper.exists(any())).thenReturn(true);
        when(episodeVideoMapper.exists(any())).thenReturn(false, true);

        assertThatThrownBy(() -> service.bindVideo(10L, new BindEpisodeVideoRequest(99L)))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(AnimeApiCode.EPISODE_VIDEO_FILE_INVALID);
        verify(fileAssetHelper, never()).claimPrivateAsset(any(), any(), any());
        verify(episodeVideoMapper, never()).insert(any(EpisodeVideo.class));
    }

    @Test
    void bindVideoRejectsWhenPrivateVideoAssetClaimFails() {
        Episode episode = buildEpisode(10L, 1L, null, EpisodePublishStatus.PUBLISHED);
        when(episodeMapper.selectOne(any())).thenReturn(episode);
        when(animeMapper.exists(any())).thenReturn(true);
        when(episodeVideoMapper.exists(any())).thenReturn(false);
        when(fileAssetHelper.claimPrivateAsset(99L, FileCategory.VIDEO, AnimeApiCode.EPISODE_VIDEO_FILE_INVALID))
                .thenThrow(new BusinessException(AnimeApiCode.EPISODE_VIDEO_FILE_INVALID));

        assertThatThrownBy(() -> service.bindVideo(10L, new BindEpisodeVideoRequest(99L)))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(AnimeApiCode.EPISODE_VIDEO_FILE_INVALID);
        verify(episodeVideoMapper, never()).insert(any(EpisodeVideo.class));
        verify(episodeVideoOutboxHelper, never()).publishTranscodeRequested(any(), eq(1), any(), any());
    }

    @Test
    void bindVideoTranslatesUniqueConflictIntoTranscodingError() {
        Episode episode = buildEpisode(10L, 1L, null, EpisodePublishStatus.PUBLISHED);
        when(episodeMapper.selectOne(any())).thenReturn(episode);
        when(animeMapper.exists(any())).thenReturn(true);
        when(episodeVideoMapper.exists(any())).thenReturn(false);
        when(fileAssetHelper.claimPrivateAsset(99L, FileCategory.VIDEO, AnimeApiCode.EPISODE_VIDEO_FILE_INVALID))
                .thenReturn(FileObjectDTO.builder().id(99L).build());
        when(identifierGenerator.nextId(any())).thenReturn(500L);
        when(episodeVideoOutboxHelper.generateHlsOutputPrefix(eq(500L), any())).thenReturn("hls/2026/12/500/");
        stubExecuteWithRollbackCompensation();
        when(episodeVideoMapper.insert(any(EpisodeVideo.class))).thenThrow(new DuplicateKeyException("dup"));

        assertThatThrownBy(() -> service.bindVideo(10L, new BindEpisodeVideoRequest(99L)))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(AnimeApiCode.EPISODE_VIDEO_TRANSCODING);
        verify(fileCleanupOutboxHelper).executeWithoutResultWithRollbackCompensation(
                eq(transactionTemplate), eq(List.of(99L)), eq("bindVideo:episodeId=10,videoId=500"), any());
        verify(episodeVideoOutboxHelper, never()).publishTranscodeRequested(any(), eq(1), any(), any());
    }

    @Test
    void bindVideoPersistsProcessingRecordAndPublishesOutboxEventAtomically() {
        Episode episode = buildEpisode(10L, 1L, null, EpisodePublishStatus.DRAFT);
        when(episodeMapper.selectOne(any())).thenReturn(episode);
        when(animeMapper.exists(any())).thenReturn(true);
        when(episodeVideoMapper.exists(any())).thenReturn(false);
        when(fileAssetHelper.claimPrivateAsset(99L, FileCategory.VIDEO, AnimeApiCode.EPISODE_VIDEO_FILE_INVALID))
                .thenReturn(FileObjectDTO.builder().id(99L).build());
        when(identifierGenerator.nextId(any())).thenReturn(501L);
        when(episodeVideoOutboxHelper.generateHlsOutputPrefix(eq(501L), any())).thenReturn("hls/2026/12/501/");
        stubExecuteWithRollbackCompensation();

        BindEpisodeVideoVO result = service.bindVideo(10L, new BindEpisodeVideoRequest(99L));

        assertThat(result.videoId()).isEqualTo("501");
        ArgumentCaptor<EpisodeVideo> insertedCaptor = ArgumentCaptor.forClass(EpisodeVideo.class);
        verify(episodeVideoMapper).insert(insertedCaptor.capture());
        assertThat(insertedCaptor.getValue().getAttemptCount()).isEqualTo(1);
        assertThat(insertedCaptor.getValue().getOutputPrefix()).isEqualTo("hls/2026/12/501/");
        verify(episodeVideoOutboxHelper).publishTranscodeRequested(501L, 1, 99L, "hls/2026/12/501/");
    }

    @Test
    void retryVideoIncrementsAttemptAndPublishesOutboxEvent() {
        Episode episode = buildEpisode(10L, 1L, null, EpisodePublishStatus.PUBLISHED);
        EpisodeVideo failed = new EpisodeVideo();
        failed.setId(502L);
        failed.setSourceFileId(99L);
        failed.setAttemptCount(1);
        failed.setOutputPrefix("hls/2026/12/502/");
        failed.setStatus(EpisodeVideoStatus.FAILED);

        when(episodeMapper.selectOne(any())).thenReturn(episode);
        when(animeMapper.exists(any())).thenReturn(true);
        when(episodeVideoMapper.selectOne(any())).thenReturn(failed);
        when(episodeVideoMapper.exists(any())).thenReturn(false);
        when(fileAssetHelper.verifyAvailablePrivateAsset(99L, FileCategory.VIDEO, AnimeApiCode.EPISODE_VIDEO_FILE_INVALID))
                .thenReturn(FileObjectDTO.builder().id(99L).build());
        stubExecuteWithoutResult();
        when(episodeVideoMapper.update(eq(null), any())).thenReturn(1);

        service.retryVideo(10L, 502L);

        verify(episodeVideoMapper).update(eq(null), any());
        verify(episodeVideoOutboxHelper).publishTranscodeRequested(502L, 2, 99L, "hls/2026/12/502/");
    }

    @Test
    void activateVideoSwitchesPointerAndEvictsPublishedEpisodeCache() {
        Episode episode = buildEpisode(10L, 1L, 500L, EpisodePublishStatus.PUBLISHED);
        EpisodeVideo readyVideo = new EpisodeVideo();
        readyVideo.setId(501L);
        readyVideo.setStatus(EpisodeVideoStatus.READY);

        when(transactionTemplate.execute(any())).thenAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            TransactionCallback<Episode> callback = invocation.getArgument(0);
            return callback.doInTransaction(null);
        });
        when(episodeMapper.selectActiveByIdForUpdate(10L)).thenReturn(episode);
        when(animeMapper.exists(any())).thenReturn(true);
        when(episodeVideoMapper.selectOne(any())).thenReturn(readyVideo);
        when(episodeVideoMapper.update(eq(null), any())).thenReturn(1);

        service.activateVideo(10L, 501L);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<LambdaUpdateWrapper<Episode>> episodeUpdateCaptor =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(episodeMapper).update(eq(null), episodeUpdateCaptor.capture());
        assertThat(episodeUpdateCaptor.getValue().getSqlSet()).contains("active_video_id");
        assertThat(episodeUpdateCaptor.getValue().getSqlSegment()).contains("id");
        assertThat(episodeUpdateCaptor.getValue().getParamNameValuePairs().values()).contains(10L, 501L);
        verify(episodeCacheHelper).evictByAnime(1L, List.of(10L), false);
    }

    @Test
    void deleteVideoLocksRecordAndPublishesCleanupOutboxEvent() {
        Episode episode = buildEpisode(10L, 1L, 500L, EpisodePublishStatus.PUBLISHED);
        EpisodeVideo oldVideo = new EpisodeVideo();
        oldVideo.setId(503L);
        oldVideo.setSourceFileId(88L);
        oldVideo.setOutputPrefix("hls/2026/12/503/");
        oldVideo.setStatus(EpisodeVideoStatus.FAILED);

        stubExecuteWithoutResult();
        when(episodeMapper.selectActiveByIdForUpdate(10L)).thenReturn(episode);
        when(animeMapper.exists(any())).thenReturn(true);
        when(episodeVideoMapper.selectOne(any())).thenReturn(oldVideo);
        when(episodeVideoMapper.update(eq(null), any())).thenReturn(1);

        service.deleteVideo(10L, 503L);

        verify(episodeVideoOutboxHelper).publishMediaCleanupRequested(List.of(88L), List.of("hls/2026/12/503/"));
    }

    private void stubExecuteWithoutResult() {
        doAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            Consumer<TransactionStatus> action = invocation.getArgument(0);
            action.accept(org.mockito.Mockito.mock(TransactionStatus.class));
            return null;
        }).when(transactionTemplate).executeWithoutResult(any());
    }

    private void stubExecuteWithRollbackCompensation() {
        doAnswer(invocation -> {
            Runnable action = invocation.getArgument(3);
            action.run();
            return null;
        }).when(fileCleanupOutboxHelper).executeWithoutResultWithRollbackCompensation(any(), any(), any(), any());
    }

    private static Episode buildEpisode(Long id, Long animeId, Long activeVideoId, EpisodePublishStatus status) {
        Episode episode = new Episode();
        episode.setId(id);
        episode.setAnimeId(animeId);
        episode.setActiveVideoId(activeVideoId);
        episode.setPublishStatus(status);
        return episode;
    }
}
