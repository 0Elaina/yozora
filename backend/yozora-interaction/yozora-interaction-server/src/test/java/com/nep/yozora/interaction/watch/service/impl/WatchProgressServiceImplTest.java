package com.nep.yozora.interaction.watch.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import com.nep.yozora.anime.api.client.EpisodeInternalClient;
import com.nep.yozora.anime.api.model.dto.EpisodeInternalSummaryDTO;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.interaction.api.constants.InteractionApiCode;
import com.nep.yozora.interaction.watch.config.InteractionWatchProperties;
import com.nep.yozora.interaction.watch.mapper.EpisodeProgressMapper;
import com.nep.yozora.interaction.watch.mapper.WatchHistoryMapper;
import com.nep.yozora.interaction.watch.model.dto.ReportWatchProgressRequest;
import com.nep.yozora.interaction.watch.model.vo.EpisodeProgressVO;

@ExtendWith(MockitoExtension.class)
class WatchProgressServiceImplTest {

    @Mock
    private EpisodeProgressMapper episodeProgressMapper;
    @Mock
    private WatchHistoryMapper watchHistoryMapper;
    @Mock
    private EpisodeInternalClient episodeInternalClient;
    @Mock
    private TransactionTemplate transactionTemplate;

    private WatchProgressServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new WatchProgressServiceImpl(
                episodeProgressMapper,
                watchHistoryMapper,
                episodeInternalClient,
                new InteractionWatchProperties(90),
                transactionTemplate);
    }

    @Test
    void reportProgressRejectsUnplayableEpisode() {
        EpisodeInternalSummaryDTO unplayable = EpisodeInternalSummaryDTO.builder()
                .id(200L).animeId(100L).playable(false).durationSeconds(1400).build();
        when(episodeInternalClient.getEpisode(200L)).thenReturn(ApiResponse.success(unplayable));

        assertThatThrownBy(() -> service.reportProgress(10L, 200L, new ReportWatchProgressRequest(300)))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(InteractionApiCode.WATCH_EPISODE_UNAVAILABLE);
        verify(episodeProgressMapper, never()).upsert(any(), any(), any(), anyInt(), anyInt(), anyBoolean(), any());
    }

    @Test
    void reportProgressClampsToDurationAndMarksCompletedAtThreshold() {
        EpisodeInternalSummaryDTO playable = EpisodeInternalSummaryDTO.builder()
                .id(200L).animeId(100L).playable(true).durationSeconds(1000).build();
        when(episodeInternalClient.getEpisode(200L)).thenReturn(ApiResponse.success(playable));
        when(transactionTemplate.execute(any())).thenAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            TransactionCallback<Boolean> callback = invocation.getArgument(0);
            return callback.doInTransaction(null);
        });
        when(episodeProgressMapper.upsert(eq(10L), eq(200L), eq(100L), eq(1000), eq(1000), eq(true), any()))
                .thenReturn(true);

        EpisodeProgressVO result = service.reportProgress(10L, 200L, new ReportWatchProgressRequest(1500));

        assertThat(result.progressSeconds()).isEqualTo(1000);
        assertThat(result.durationSeconds()).isEqualTo(1000);
        assertThat(result.completed()).isTrue();
        verify(watchHistoryMapper).upsert(eq(10L), eq(100L), eq(200L), eq(1000), eq(1000), eq(true), any());
    }

    @Test
    void reportProgressPreservesStickyCompletionFromDatabaseUpsert() {
        EpisodeInternalSummaryDTO playable = EpisodeInternalSummaryDTO.builder()
                .id(200L).animeId(100L).playable(true).durationSeconds(1000).build();
        when(episodeInternalClient.getEpisode(200L)).thenReturn(ApiResponse.success(playable));
        when(transactionTemplate.execute(any())).thenAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            TransactionCallback<Boolean> callback = invocation.getArgument(0);
            return callback.doInTransaction(null);
        });
        // 模拟用户重看开头（未达 90% 阈值），但库内 upsert 返回既有 completed=true
        when(episodeProgressMapper.upsert(eq(10L), eq(200L), eq(100L), eq(100), eq(1000), eq(false), any()))
                .thenReturn(true);

        EpisodeProgressVO result = service.reportProgress(10L, 200L, new ReportWatchProgressRequest(100));

        assertThat(result.completed()).isTrue();
        verify(watchHistoryMapper).upsert(eq(10L), eq(100L), eq(200L), eq(100), eq(1000), eq(true), any());
    }
}
