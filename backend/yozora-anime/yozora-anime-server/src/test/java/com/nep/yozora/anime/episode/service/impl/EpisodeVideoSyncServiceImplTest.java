package com.nep.yozora.anime.episode.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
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
                episodeVideoMapper, episodeMapper, animeMapper, episodeCacheHelper, transactionTemplate);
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
    void syncTranscodeResultIgnoresLateSucceededCallbackAfterTimeoutMarkedFailed() {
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
                        .masterPlaylistKey("hls/2026/12/503/exec1/master.m3u8")
                        .variants(List.of())
                        .build())
                .finishedAt(TimeUtils.utcNow())
                .build();

        when(episodeVideoMapper.selectOne(any())).thenReturn(timedOut);

        syncService.syncTranscodeResult(lateSucceeded);

        verify(episodeVideoMapper, never()).update(eq(null), any());
        verify(episodeMapper, never()).update(eq(null), any());
        verify(episodeCacheHelper, never()).evictByAnime(any(), any(), eq(false));
    }
}
