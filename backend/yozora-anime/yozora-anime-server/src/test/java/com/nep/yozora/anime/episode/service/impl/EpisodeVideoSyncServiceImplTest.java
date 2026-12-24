package com.nep.yozora.anime.episode.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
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
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.nep.yozora.anime.catalog.mapper.AnimeMapper;
import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.anime.episode.mapper.EpisodeMapper;
import com.nep.yozora.anime.episode.mapper.EpisodeVideoMapper;
import com.nep.yozora.anime.episode.model.entity.Episode;
import com.nep.yozora.anime.episode.model.entity.EpisodeVideo;
import com.nep.yozora.anime.episode.model.enums.EpisodePublishStatus;
import com.nep.yozora.anime.episode.model.enums.EpisodeVideoStatus;
import com.nep.yozora.anime.episode.support.EpisodeCacheHelper;
import com.nep.yozora.anime.episode.support.EpisodeVideoOutboxHelper;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.file.api.model.dto.VideoHlsResultDTO;
import com.nep.yozora.file.api.model.enums.VideoTranscodeStatus;
import com.nep.yozora.file.api.model.event.VideoTranscodeFinishedEvent;

@ExtendWith(MockitoExtension.class)
class EpisodeVideoSyncServiceImplTest {

    @Mock
    private EpisodeVideoMapper episodeVideoMapper;
    @Mock
    private EpisodeMapper episodeMapper;
    @Mock
    private AnimeMapper animeMapper;
    @Mock
    private EpisodeCacheHelper episodeCacheHelper;
    @Mock
    private EpisodeVideoOutboxHelper episodeVideoOutboxHelper;
    @Mock
    private TransactionTemplate transactionTemplate;

    private EpisodeVideoSyncServiceImpl syncService;

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, Anime.class);
        TableInfoHelper.initTableInfo(assistant, Episode.class);
        TableInfoHelper.initTableInfo(assistant, EpisodeVideo.class);
    }

    @BeforeEach
    void setUp() {
        syncService = new EpisodeVideoSyncServiceImpl(
                episodeVideoMapper, episodeMapper, animeMapper, episodeCacheHelper, episodeVideoOutboxHelper, transactionTemplate);
    }

    @Test
    void syncTranscodeResultActivatesSucceededVideoAndRetiresOldActiveVideo() {
        EpisodeVideo matched = new EpisodeVideo();
        matched.setId(501L);
        matched.setEpisodeId(10L);
        matched.setAttemptCount(2);
        matched.setStatus(EpisodeVideoStatus.PROCESSING);

        Episode episode = new Episode();
        episode.setId(10L);
        episode.setAnimeId(1L);
        episode.setActiveVideoId(500L);
        episode.setPublishStatus(EpisodePublishStatus.PUBLISHED);

        VideoTranscodeFinishedEvent event = VideoTranscodeFinishedEvent.builder()
                .videoId(501L)
                .attempt(2)
                .sourceFileId(99L)
                .status(VideoTranscodeStatus.SUCCEEDED)
                .result(VideoHlsResultDTO.builder()
                        .durationSeconds(1440)
                        .sourceWidth(1920)
                        .sourceHeight(1080)
                        .masterPlaylistKey("hls/2026/12/501/master.m3u8")
                        .variants(List.of())
                        .build())
                .finishedAt(TimeUtils.utcNow())
                .build();

        when(episodeVideoMapper.selectOne(any())).thenReturn(matched);
        when(transactionTemplate.execute(any())).thenAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            TransactionCallback<Episode> callback = invocation.getArgument(0);
            return callback.doInTransaction(null);
        });
        when(episodeMapper.selectActiveByIdForUpdate(10L)).thenReturn(episode);
        when(animeMapper.exists(any())).thenReturn(true);
        when(episodeVideoMapper.update(eq(null), any())).thenReturn(1);

        syncService.syncTranscodeResult(event);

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
    void syncTranscodeResultIgnoresStaleAttemptCallback() {
        EpisodeVideo current = new EpisodeVideo();
        current.setId(501L);
        current.setEpisodeId(10L);
        current.setAttemptCount(2);
        current.setStatus(EpisodeVideoStatus.PROCESSING);

        VideoTranscodeFinishedEvent staleEvent = VideoTranscodeFinishedEvent.builder()
                .videoId(501L)
                .attempt(1)
                .sourceFileId(99L)
                .status(VideoTranscodeStatus.FAILED)
                .errorMessage("old attempt failed")
                .finishedAt(TimeUtils.utcNow())
                .build();

        when(episodeVideoMapper.selectOne(any())).thenReturn(current);

        syncService.syncTranscodeResult(staleEvent);

        verify(episodeVideoMapper, never()).update(eq(null), any());
        verify(episodeMapper, never()).update(eq(null), any());
        verify(episodeCacheHelper, never()).evictByAnime(any(), any(), eq(false));
    }

    @Test
    void syncTranscodeResultMarksFailedWhenSucceededEventLacksMasterPlaylist() {
        EpisodeVideo matched = new EpisodeVideo();
        matched.setId(502L);
        matched.setEpisodeId(10L);
        matched.setAttemptCount(1);
        matched.setStatus(EpisodeVideoStatus.PROCESSING);

        VideoTranscodeFinishedEvent missingPlaylist = VideoTranscodeFinishedEvent.builder()
                .videoId(502L)
                .attempt(1)
                .sourceFileId(99L)
                .status(VideoTranscodeStatus.SUCCEEDED)
                .result(VideoHlsResultDTO.builder()
                        .durationSeconds(1440)
                        .masterPlaylistKey("  ")
                        .build())
                .finishedAt(TimeUtils.utcNow())
                .build();

        when(episodeVideoMapper.selectOne(any())).thenReturn(matched);
        when(episodeVideoMapper.update(eq(null), any())).thenReturn(1);

        syncService.syncTranscodeResult(missingPlaylist);

        verify(episodeVideoMapper).update(eq(null), any());
        verify(episodeMapper, never()).update(eq(null), any());
        verify(episodeCacheHelper, never()).evictByAnime(any(), any(), eq(false));
    }

    @Test
    void syncTranscodeResultIgnoresLateSucceededCallbackAfterTimeoutMarkedFailedAndQueuesCleanup() {
        EpisodeVideo timedOut = new EpisodeVideo();
        timedOut.setId(503L);
        timedOut.setEpisodeId(10L);
        timedOut.setAttemptCount(1);
        timedOut.setStatus(EpisodeVideoStatus.FAILED);

        VideoTranscodeFinishedEvent lateSucceeded = VideoTranscodeFinishedEvent.builder()
                .videoId(503L)
                .attempt(1)
                .sourceFileId(99L)
                .status(VideoTranscodeStatus.SUCCEEDED)
                .result(VideoHlsResultDTO.builder()
                        .durationSeconds(1440)
                        .sourceWidth(1920)
                        .sourceHeight(1080)
                        .masterPlaylistKey("hls/2026/12/503/a1b2c3d4e5f6/master.m3u8")
                        .variants(List.of())
                        .build())
                .finishedAt(TimeUtils.utcNow())
                .build();

        when(episodeVideoMapper.selectOne(any())).thenReturn(timedOut);
        stubExecuteWithoutResult();

        syncService.syncTranscodeResult(lateSucceeded);

        verify(episodeVideoMapper, never()).update(eq(null), any());
        verify(episodeMapper, never()).update(eq(null), any());
        verify(episodeCacheHelper, never()).evictByAnime(any(), any(), eq(false));
        verify(episodeVideoOutboxHelper).publishMediaCleanupRequested(
                List.of(), List.of("hls/2026/12/503/a1b2c3d4e5f6/"));
    }

    @Test
    void syncTranscodeResultQueuesCleanupForDeletedVersionLateSucceededCallback() {
        VideoTranscodeFinishedEvent deletedSucceeded = VideoTranscodeFinishedEvent.builder()
                .videoId(504L)
                .attempt(1)
                .sourceFileId(100L)
                .status(VideoTranscodeStatus.SUCCEEDED)
                .result(VideoHlsResultDTO.builder()
                        .durationSeconds(1440)
                        .masterPlaylistKey("hls/2026/12/504/deadbeef1234/master.m3u8")
                        .variants(List.of())
                        .build())
                .finishedAt(TimeUtils.utcNow())
                .build();

        when(episodeVideoMapper.selectOne(any())).thenReturn(null);
        stubExecuteWithoutResult();

        syncService.syncTranscodeResult(deletedSucceeded);

        verify(episodeVideoOutboxHelper).publishMediaCleanupRequested(
                List.of(), List.of("hls/2026/12/504/deadbeef1234/"));
    }

    @Test
    void syncTranscodeResultDoesNotCleanupWhenDuplicateCallbackMatchesAdoptedMasterPlaylist() {
        EpisodeVideo ready = new EpisodeVideo();
        ready.setId(505L);
        ready.setEpisodeId(10L);
        ready.setAttemptCount(1);
        ready.setStatus(EpisodeVideoStatus.READY);
        ready.setMasterPlaylistKey("hls/2026/12/505/111122223333/master.m3u8");

        VideoTranscodeFinishedEvent duplicateEvent = VideoTranscodeFinishedEvent.builder()
                .videoId(505L)
                .attempt(1)
                .sourceFileId(101L)
                .status(VideoTranscodeStatus.SUCCEEDED)
                .result(VideoHlsResultDTO.builder()
                        .durationSeconds(1440)
                        .masterPlaylistKey("hls/2026/12/505/111122223333/master.m3u8")
                        .variants(List.of())
                        .build())
                .finishedAt(TimeUtils.utcNow())
                .build();

        when(episodeVideoMapper.selectOne(any())).thenReturn(ready);

        syncService.syncTranscodeResult(duplicateEvent);

        verify(episodeVideoOutboxHelper, never()).publishMediaCleanupRequested(any(), any());
    }

    @Test
    void syncTranscodeResultQueuesCleanupForRedundantDuplicateExecutionSubdirOnReadyVideo() {
        EpisodeVideo ready = new EpisodeVideo();
        ready.setId(505L);
        ready.setEpisodeId(10L);
        ready.setAttemptCount(1);
        ready.setStatus(EpisodeVideoStatus.READY);
        ready.setMasterPlaylistKey("hls/2026/12/505/111122223333/master.m3u8");

        VideoTranscodeFinishedEvent duplicateRunEvent = VideoTranscodeFinishedEvent.builder()
                .videoId(505L)
                .attempt(1)
                .sourceFileId(101L)
                .status(VideoTranscodeStatus.SUCCEEDED)
                .result(VideoHlsResultDTO.builder()
                        .durationSeconds(1440)
                        .masterPlaylistKey("hls/2026/12/505/444455556666/master.m3u8")
                        .variants(List.of())
                        .build())
                .finishedAt(TimeUtils.utcNow())
                .build();

        when(episodeVideoMapper.selectOne(any())).thenReturn(ready);
        stubExecuteWithoutResult();

        syncService.syncTranscodeResult(duplicateRunEvent);

        verify(episodeVideoOutboxHelper).publishMediaCleanupRequested(
                List.of(), List.of("hls/2026/12/505/444455556666/"));
    }

    private void stubExecuteWithoutResult() {
        doAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            Consumer<TransactionStatus> action = invocation.getArgument(0);
            action.accept(org.mockito.Mockito.mock(TransactionStatus.class));
            return null;
        }).when(transactionTemplate).executeWithoutResult(any());
    }
}
