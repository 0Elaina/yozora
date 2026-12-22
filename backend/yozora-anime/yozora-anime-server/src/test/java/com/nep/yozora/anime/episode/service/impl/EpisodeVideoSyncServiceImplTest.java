package com.nep.yozora.anime.episode.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
import com.nep.yozora.file.api.model.enums.FileJobStatus;
import com.nep.yozora.file.api.model.enums.FileJobType;
import com.nep.yozora.file.api.model.event.FileJobFinishedEvent;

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
    void syncJobResultsActivatesSucceededVideoAndRetiresOldActiveVideo() {
        EpisodeVideo matched = new EpisodeVideo();
        matched.setId(501L);
        matched.setEpisodeId(10L);
        matched.setJobId(701L);

        Episode episode = new Episode();
        episode.setId(10L);
        episode.setAnimeId(1L);
        episode.setActiveVideoId(500L);
        episode.setPublishStatus(EpisodePublishStatus.PUBLISHED);

        FileJobFinishedEvent event = FileJobFinishedEvent.builder()
                .jobId(701L)
                .jobType(FileJobType.VIDEO_HLS)
                .sourceFileId(99L)
                .status(FileJobStatus.SUCCEEDED)
                .result(VideoHlsResultDTO.builder()
                        .durationSeconds(1440)
                        .sourceWidth(1920)
                        .sourceHeight(1080)
                        .masterPlaylistKey("hls/701/master.m3u8")
                        .variants(List.of())
                        .build())
                .finishedAt(TimeUtils.utcNow())
                .build();

        when(episodeVideoMapper.selectList(any())).thenReturn(List.of(matched));
        when(transactionTemplate.execute(any())).thenAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            TransactionCallback<Episode> callback = invocation.getArgument(0);
            return callback.doInTransaction(null);
        });
        when(episodeMapper.selectActiveByIdForUpdate(10L)).thenReturn(episode);
        when(animeMapper.exists(any())).thenReturn(true);
        when(episodeVideoMapper.update(eq(null), any())).thenReturn(1);

        int updated = syncService.syncJobResults(List.of(event));

        assertThat(updated).isEqualTo(1);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<LambdaUpdateWrapper<EpisodeVideo>> videoUpdateCaptor =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(episodeVideoMapper, org.mockito.Mockito.times(2)).update(eq(null), videoUpdateCaptor.capture());
        List<LambdaUpdateWrapper<EpisodeVideo>> videoUpdates = videoUpdateCaptor.getAllValues();
        String newVideoSqlSet = videoUpdates.get(0).getSqlSet();
        assertThat(newVideoSqlSet).contains("status", "master_playlist_key", "replaced_at");
        assertThat(videoUpdates.get(0).getSqlSegment()).contains("id");
        assertThat(videoUpdates.get(0).getParamNameValuePairs().values())
                .contains(501L, EpisodeVideoStatus.READY, "hls/701/master.m3u8");
        Matcher replacedAtMatcher = Pattern.compile("replaced_at=#\\{ew\\.paramNameValuePairs\\.([^}]+)\\}")
                .matcher(newVideoSqlSet);
        assertThat(replacedAtMatcher.find()).isTrue();
        assertThat(videoUpdates.get(0).getParamNameValuePairs().get(replacedAtMatcher.group(1))).isNull();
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
        verify(episodeCacheHelper).evictByAnimes(any(), any(), eq(false));
    }

    @Test
    void syncJobResultsMarksFailedWhenSucceededEventLacksMasterPlaylist() {
        EpisodeVideo matched = new EpisodeVideo();
        matched.setId(502L);
        matched.setEpisodeId(10L);
        matched.setJobId(702L);

        FileJobFinishedEvent missingPlaylist = FileJobFinishedEvent.builder()
                .jobId(702L)
                .jobType(FileJobType.VIDEO_HLS)
                .sourceFileId(99L)
                .status(FileJobStatus.SUCCEEDED)
                .result(VideoHlsResultDTO.builder()
                        .durationSeconds(1440)
                        .masterPlaylistKey("  ")
                        .build())
                .finishedAt(TimeUtils.utcNow())
                .build();

        when(episodeVideoMapper.selectList(any())).thenReturn(List.of(matched));
        when(episodeVideoMapper.batchMarkFailed(any(), any())).thenReturn(1);

        int updated = syncService.syncJobResults(List.of(missingPlaylist));

        assertThat(updated).isEqualTo(1);
        verify(episodeVideoMapper).batchMarkFailed(any(), any());
        verify(episodeMapper, never()).update(eq(null), any());
        verify(episodeCacheHelper, never()).evictByAnimes(any(), any(), eq(false));
    }
}
