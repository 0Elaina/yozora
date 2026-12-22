package com.nep.yozora.anime.episode.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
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
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.file.api.client.FileJobInternalClient;
import com.nep.yozora.file.api.constants.FileApiCode;
import com.nep.yozora.file.api.model.dto.FileJobDTO;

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
    private FileJobInternalClient fileJobInternalClient;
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
                episodeCacheHelper, episodeMapper, animeMapper, episodeVideoMapper, fileJobInternalClient,
                transactionTemplate);
    }

    @Test
    void bindVideoRejectsInvalidFileErrorFromFileService() {
        Episode episode = buildEpisode(10L, 1L, null, EpisodePublishStatus.PUBLISHED);
        when(episodeMapper.selectOne(any())).thenReturn(episode);
        when(animeMapper.exists(any())).thenReturn(true);
        when(episodeVideoMapper.exists(any())).thenReturn(false);
        when(fileJobInternalClient.createJob(any()))
                .thenThrow(new BusinessException(FileApiCode.FILE_INVALID_STATUS));

        assertThatThrownBy(() -> service.bindVideo(10L, new BindEpisodeVideoRequest(99L)))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(AnimeApiCode.EPISODE_VIDEO_FILE_INVALID);
        verify(episodeVideoMapper, never()).insert(any(EpisodeVideo.class));
    }

    @Test
    void bindVideoCompensatesRemoteJobWhenLocalInsertHitsUniqueConflict() {
        Episode episode = buildEpisode(10L, 1L, null, EpisodePublishStatus.PUBLISHED);
        when(episodeMapper.selectOne(any())).thenReturn(episode);
        when(animeMapper.exists(any())).thenReturn(true);
        when(episodeVideoMapper.exists(any())).thenReturn(false);
        when(fileJobInternalClient.createJob(any()))
                .thenReturn(ApiResponse.success(FileJobDTO.builder().id(700L).build()));
        when(episodeVideoMapper.insert(any(EpisodeVideo.class))).thenThrow(new DuplicateKeyException("dup"));

        assertThatThrownBy(() -> service.bindVideo(10L, new BindEpisodeVideoRequest(99L)))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(AnimeApiCode.EPISODE_VIDEO_TRANSCODING);
        verify(fileJobInternalClient).deleteJob(700L);
    }

    @Test
    void bindVideoPersistsProcessingRecordAndReturnsIds() {
        Episode episode = buildEpisode(10L, 1L, null, EpisodePublishStatus.DRAFT);
        when(episodeMapper.selectOne(any())).thenReturn(episode);
        when(animeMapper.exists(any())).thenReturn(true);
        when(episodeVideoMapper.exists(any())).thenReturn(false);
        when(fileJobInternalClient.createJob(any()))
                .thenReturn(ApiResponse.success(FileJobDTO.builder().id(701L).build()));
        when(episodeVideoMapper.insert(any(EpisodeVideo.class))).thenAnswer(invocation -> {
            EpisodeVideo video = invocation.getArgument(0);
            video.setId(501L);
            return 1;
        });

        BindEpisodeVideoVO result = service.bindVideo(10L, new BindEpisodeVideoRequest(99L));

        assertThat(result.videoId()).isEqualTo("501");
        assertThat(result.jobId()).isEqualTo("701");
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
        ArgumentCaptor<LambdaUpdateWrapper<EpisodeVideo>> videoUpdateCaptor =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(episodeVideoMapper, org.mockito.Mockito.times(2)).update(eq(null), videoUpdateCaptor.capture());
        List<LambdaUpdateWrapper<EpisodeVideo>> videoUpdates = videoUpdateCaptor.getAllValues();
        assertThat(videoUpdates.get(0).getSqlSet()).contains("replaced_at");
        assertThat(videoUpdates.get(0).getSqlSegment()).contains("id", "status");
        assertThat(videoUpdates.get(0).getParamNameValuePairs().values()).contains(501L, EpisodeVideoStatus.READY);
        assertThat(videoUpdates.get(0).getParamNameValuePairs().values()).containsNull();
        assertThat(videoUpdates.get(1).getSqlSet()).contains("replaced_at");
        assertThat(videoUpdates.get(1).getSqlSegment()).contains("id");
        assertThat(videoUpdates.get(1).getParamNameValuePairs().values()).contains(500L).doesNotContainNull();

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
    void retryVideoCallsRemoteAndResetsFailedVideoToProcessing() {
        Episode episode = buildEpisode(10L, 1L, null, EpisodePublishStatus.PUBLISHED);
        EpisodeVideo failed = new EpisodeVideo();
        failed.setId(502L);
        failed.setJobId(702L);
        failed.setStatus(EpisodeVideoStatus.FAILED);

        when(episodeMapper.selectOne(any())).thenReturn(episode);
        when(animeMapper.exists(any())).thenReturn(true);
        when(episodeVideoMapper.selectOne(any())).thenReturn(failed);
        when(episodeVideoMapper.exists(any())).thenReturn(false);
        when(episodeVideoMapper.update(eq(null), any())).thenReturn(1);

        service.retryVideo(10L, 502L);

        verify(fileJobInternalClient).retryJob(702L);
        verify(episodeVideoMapper).update(eq(null), any());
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
