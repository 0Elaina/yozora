package com.nep.yozora.file.work.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.unit.DataSize;

import com.nep.yozora.common.outbox.service.OutboxPublisher;
import com.nep.yozora.file.api.constants.FileEventConstants;
import com.nep.yozora.file.api.model.dto.VideoHlsResultDTO;
import com.nep.yozora.file.api.model.enums.FileStatus;
import com.nep.yozora.file.api.model.enums.VideoTranscodeStatus;
import com.nep.yozora.file.api.model.event.VideoTranscodeFinishedEvent;
import com.nep.yozora.file.api.model.event.VideoTranscodeRequestedEvent;
import com.nep.yozora.file.asset.mapper.FileObjectMapper;
import com.nep.yozora.file.asset.model.entity.FileObject;
import com.nep.yozora.file.common.storage.StorageTransferService;
import com.nep.yozora.file.config.properties.FileProperties;
import com.nep.yozora.file.video.service.VideoHlsService;

@ExtendWith(MockitoExtension.class)
class VideoTranscodeWorkerServiceTest {

    @Mock
    private FileObjectMapper fileObjectMapper;
    @Mock
    private StorageTransferService storageTransferService;
    @Mock
    private VideoHlsService videoHlsService;
    @Mock
    private OutboxPublisher outboxPublisher;
    @Mock
    private TransactionTemplate transactionTemplate;

    private VideoTranscodeWorkerService workerService;

    @BeforeEach
    void setUp() {
        FileProperties properties = new FileProperties(
                new FileProperties.Storage(
                        "http://localhost:9000",
                        "http://localhost:9000/yozora-public",
                        "us-east-1",
                        "ak",
                        "sk",
                        "yozora-public",
                        "yozora-private",
                        true,
                        false,
                        List.of(),
                        Duration.ofMinutes(15),
                        Duration.ofMinutes(15),
                        2),
                new FileProperties.Upload(DataSize.ofMegabytes(5), DataSize.ofMegabytes(10)),
                new FileProperties.Cleanup(false, "0 0/30 * * * ?", Duration.ofHours(24), Duration.ofHours(24), 100),
                new FileProperties.Multipart(
                        DataSize.ofGigabytes(5),
                        DataSize.ofMegabytes(10),
                        10000,
                        100,
                        Duration.ofHours(24),
                        Duration.ofMinutes(15)));
        workerService = new VideoTranscodeWorkerService(
                fileObjectMapper,
                storageTransferService,
                videoHlsService,
                outboxPublisher,
                transactionTemplate,
                properties);
    }

    @Test
    void processWritesToImmutableExecutionSubdirWithoutDeletingBasePrefix() {
        stubExecuteWithoutResult();
        FileObject source = new FileObject();
        source.setId(9001L);
        source.setBucket("yozora-private");
        source.setObjectKey("videos/2026/12/src.mp4");
        source.setStatus(FileStatus.AVAILABLE);
        when(fileObjectMapper.selectById(9001L)).thenReturn(source);

        VideoHlsResultDTO hlsResult = VideoHlsResultDTO.builder()
                .durationSeconds(1440)
                .sourceWidth(1920)
                .sourceHeight(1080)
                .masterPlaylistKey("hls/2026/12/7001/exec/master.m3u8")
                .variants(List.of())
                .build();
        when(videoHlsService.transcodeToHls(
                anyString(), eq("yozora-private"), eq("videos/2026/12/src.mp4"), eq("yozora-public"), anyString()))
                .thenReturn(hlsResult);

        workerService.process(new VideoTranscodeRequestedEvent(7001L, 2, 9001L, "hls/2026/12/7001/"));

        verify(storageTransferService, never()).deleteByPrefix(anyString(), anyString());
        ArgumentCaptor<String> workDirCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> prefixCaptor = ArgumentCaptor.forClass(String.class);
        verify(videoHlsService).transcodeToHls(
                workDirCaptor.capture(),
                eq("yozora-private"),
                eq("videos/2026/12/src.mp4"),
                eq("yozora-public"),
                prefixCaptor.capture());
        assertThat(workDirCaptor.getValue()).matches("^7001-[0-9a-f]{12}$");
        assertThat(prefixCaptor.getValue()).matches("^hls/2026/12/7001/[0-9a-f]{12}/$");

        ArgumentCaptor<VideoTranscodeFinishedEvent> captor = ArgumentCaptor.forClass(VideoTranscodeFinishedEvent.class);
        verify(outboxPublisher).publish(
                eq(FileEventConstants.EXCHANGE),
                eq(FileEventConstants.ROUTING_KEY_VIDEO_TRANSCODE_SUCCEEDED),
                eq(FileEventConstants.EVENT_TYPE_VIDEO_TRANSCODE_FINISHED),
                captor.capture());
        VideoTranscodeFinishedEvent published = captor.getValue();
        assertThat(published.videoId()).isEqualTo(7001L);
        assertThat(published.attempt()).isEqualTo(2);
        assertThat(published.status()).isEqualTo(VideoTranscodeStatus.SUCCEEDED);
        assertThat(published.result()).isEqualTo(hlsResult);
    }

    @Test
    void processCleansOnlyFailedExecutionSubdirAndPublishesFailedEventOnException() {
        stubExecuteWithoutResult();
        FileObject source = new FileObject();
        source.setId(9002L);
        source.setBucket("yozora-private");
        source.setObjectKey("videos/2026/12/broken.mp4");
        source.setStatus(FileStatus.AVAILABLE);
        when(fileObjectMapper.selectById(9002L)).thenReturn(source);
        when(videoHlsService.transcodeToHls(any(), any(), any(), any(), any()))
                .thenThrow(new IllegalStateException("ffmpeg exit code 1"));

        workerService.process(new VideoTranscodeRequestedEvent(7002L, 1, 9002L, "hls/2026/12/7002/"));

        ArgumentCaptor<String> cleanedPrefixCaptor = ArgumentCaptor.forClass(String.class);
        verify(storageTransferService).deleteByPrefixQuietly(eq("yozora-public"), cleanedPrefixCaptor.capture());
        assertThat(cleanedPrefixCaptor.getValue()).matches("^hls/2026/12/7002/[0-9a-f]{12}/$");
        verify(storageTransferService, never()).deleteByPrefixQuietly("yozora-public", "hls/2026/12/7002/");

        ArgumentCaptor<VideoTranscodeFinishedEvent> captor = ArgumentCaptor.forClass(VideoTranscodeFinishedEvent.class);
        verify(outboxPublisher).publish(
                eq(FileEventConstants.EXCHANGE),
                eq(FileEventConstants.ROUTING_KEY_VIDEO_TRANSCODE_FAILED),
                eq(FileEventConstants.EVENT_TYPE_VIDEO_TRANSCODE_FINISHED),
                captor.capture());
        VideoTranscodeFinishedEvent published = captor.getValue();
        assertThat(published.videoId()).isEqualTo(7002L);
        assertThat(published.attempt()).isEqualTo(1);
        assertThat(published.status()).isEqualTo(VideoTranscodeStatus.FAILED);
        assertThat(published.errorMessage()).isEqualTo("ffmpeg exit code 1");
    }

    @Test
    void processPreservesUploadedOutputAndRethrowsWhenSucceededOutboxCommitFails() {
        FileObject source = new FileObject();
        source.setId(9003L);
        source.setBucket("yozora-private");
        source.setObjectKey("videos/2026/12/ok.mp4");
        source.setStatus(FileStatus.AVAILABLE);
        when(fileObjectMapper.selectById(9003L)).thenReturn(source);

        VideoHlsResultDTO hlsResult = VideoHlsResultDTO.builder()
                .durationSeconds(1440)
                .masterPlaylistKey("hls/2026/12/7003/aabbccddeeff/master.m3u8")
                .variants(List.of())
                .build();
        when(videoHlsService.transcodeToHls(
                anyString(), eq("yozora-private"), eq("videos/2026/12/ok.mp4"), eq("yozora-public"), anyString()))
                .thenReturn(hlsResult);
        doThrow(new IllegalStateException("commit outcome unknown"))
                .when(transactionTemplate).executeWithoutResult(any());

        assertThatThrownBy(() -> workerService.process(
                new VideoTranscodeRequestedEvent(7003L, 1, 9003L, "hls/2026/12/7003/")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("commit outcome unknown");

        verify(storageTransferService, never()).deleteByPrefix(anyString(), anyString());
        verify(storageTransferService, never()).deleteByPrefixQuietly(anyString(), anyString());
        verify(outboxPublisher, never()).publish(
                anyString(), eq(FileEventConstants.ROUTING_KEY_VIDEO_TRANSCODE_FAILED), anyString(), any());
    }

    private void stubExecuteWithoutResult() {
        doAnswer(invocation -> {
            java.util.function.Consumer<TransactionStatus> consumer = invocation.getArgument(0);
            consumer.accept(org.mockito.Mockito.mock(TransactionStatus.class));
            return null;
        }).when(transactionTemplate).executeWithoutResult(any());
    }
}
