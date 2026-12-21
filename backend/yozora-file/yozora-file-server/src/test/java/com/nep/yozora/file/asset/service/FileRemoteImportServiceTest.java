package com.nep.yozora.file.asset.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.util.unit.DataSize;

import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.file.api.constants.FileApiCode;
import com.nep.yozora.file.api.model.dto.FileObjectDTO;
import com.nep.yozora.file.api.model.dto.FileRemoteImportRequest;
import com.nep.yozora.file.api.model.enums.FileCategory;
import com.nep.yozora.file.api.model.enums.FileStatus;
import com.nep.yozora.file.api.model.enums.FileVisibility;
import com.nep.yozora.file.asset.model.entity.FileObject;
import com.nep.yozora.file.asset.support.RemoteFileFetcher;
import com.nep.yozora.file.common.enums.FileType;
import com.nep.yozora.file.common.storage.ObjectStorageService;
import com.nep.yozora.file.common.support.FileContentInspector;
import com.nep.yozora.file.config.properties.FileProperties;

@ExtendWith(MockitoExtension.class)
class FileRemoteImportServiceTest {

    @Mock
    private RemoteFileFetcher remoteFileFetcher;

    @Mock
    private FileContentInspector fileContentInspector;

    @Mock
    private ObjectStorageService objectStorageService;

    @Mock
    private FileAssetService fileAssetService;

    private FileRemoteImportService importService;

    @BeforeEach
    void setUp() {
        FileProperties props = new FileProperties(
                new FileProperties.Storage(
                        "http://localhost:9000", "http://localhost:9000/yozora-public", "us-east-1",
                        "ak", "sk", "yozora-public", "yozora-private", true, false, List.of(),
                        Duration.ofMinutes(15), Duration.ofMinutes(15), 4),
                new FileProperties.Upload(DataSize.ofMegabytes(5), DataSize.ofMegabytes(10)),
                new FileProperties.Cleanup(true, "0 0/30 * * * ?", Duration.ofHours(24), Duration.ofHours(24), 100),
                new FileProperties.Multipart(
                        DataSize.ofGigabytes(5), DataSize.ofMegabytes(10), 10000, 100,
                        Duration.ofHours(24), Duration.ofMinutes(15)));
        importService = new FileRemoteImportService(
                remoteFileFetcher, fileContentInspector, objectStorageService, fileAssetService, props);
    }

    @Test
    void importsPublicImageAndCleansUpS3WhenPersistFails() {
        byte[] jpegBytes = new byte[] { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0 };
        FileRemoteImportRequest req = new FileRemoteImportRequest(
                "https://lain.bgm.tv/pic/cover/l/ab/cd/12345.jpg",
                FileCategory.IMAGE,
                FileVisibility.PUBLIC,
                100L,
                AccountType.ADMIN,
                null);

        when(remoteFileFetcher.fetch(req.url()))
                .thenReturn(new RemoteFileFetcher.RemoteFetchResult(jpegBytes, "12345.jpg"));
        when(fileContentInspector.detectAndVerify(jpegBytes, FileCategory.IMAGE)).thenReturn(FileType.JPEG);
        when(objectStorageService.putObject(eq("yozora-public"), any(), eq("image/jpeg"), eq(jpegBytes)))
                .thenReturn("etag123");
        when(fileAssetService.createFile(any(FileObject.class))).thenAnswer(inv -> {
            FileObject fo = inv.getArgument(0);
            fo.setId(9001L);
            return fo;
        });
        when(objectStorageService.resolveAccessUrl(eq(FileStatus.AVAILABLE), eq(FileVisibility.PUBLIC),
                eq("yozora-public"), any(), eq(false)))
                .thenReturn("http://localhost:9000/yozora-public/images/2026/12/test.jpg");

        FileObjectDTO dto = importService.importFromUrl(req);
        assertThat(dto.id()).isEqualTo(9001L);
        assertThat(dto.originalName()).isEqualTo("12345.jpg");
        assertThat(dto.contentType()).isEqualTo("image/jpeg");

        // 模拟落库异常时补偿删除已写入 S3 对象
        when(fileAssetService.createFile(any(FileObject.class)))
                .thenThrow(new BusinessException(FileApiCode.FILE_INVALID_STATUS));
        assertThatThrownBy(() -> importService.importFromUrl(req))
                .isInstanceOf(BusinessException.class);
        verify(objectStorageService).deleteObjectQuietly(eq("yozora-public"), any());
    }
}
