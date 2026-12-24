package com.nep.yozora.file.work.listener;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.util.unit.DataSize;

import com.nep.yozora.common.core.utils.TimeUtils;

import com.nep.yozora.file.api.model.event.MediaCleanupRequestedEvent;
import com.nep.yozora.file.asset.service.FileAssetService;
import com.nep.yozora.file.common.storage.StorageTransferService;
import com.nep.yozora.file.config.properties.FileProperties;

@ExtendWith(MockitoExtension.class)
class MediaCleanupListenerTest {

    @Mock
    private FileAssetService fileAssetService;
    @Mock
    private StorageTransferService storageTransferService;

    private MediaCleanupListener listener;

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
        listener = new MediaCleanupListener(fileAssetService, storageTransferService, properties);
    }

    @Test
    void deletesSoftFilesWithFenceAndOnlyValidHlsPrefixes() {
        OffsetDateTime requestedAt = TimeUtils.utcNow().minusMinutes(5);
        listener.onMediaCleanupRequested(new MediaCleanupRequestedEvent(
                List.of(101L, 102L, 101L),
                List.of(
                        "hls/2026/12/7001/",
                        "hls/",
                        "images/2026/12/101/",
                        "hls/2026/../escape/"),
                requestedAt));

        verify(fileAssetService).batchSoftDeleteFilesBefore(List.of(101L, 102L), requestedAt);
        verify(storageTransferService).deleteByPrefix("yozora-public", "hls/2026/12/7001/");
        verify(storageTransferService, never()).deleteByPrefix("yozora-public", "hls/");
        verify(storageTransferService, never()).deleteByPrefix("yozora-public", "images/2026/12/101/");
    }
}
