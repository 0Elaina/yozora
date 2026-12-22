package com.nep.yozora.file.asset.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.util.unit.DataSize;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.context.AuthAccount;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.file.api.constants.FileApiCode;
import com.nep.yozora.file.api.model.enums.FileCategory;
import com.nep.yozora.file.api.model.enums.FileStatus;
import com.nep.yozora.file.api.model.enums.FileVisibility;
import com.nep.yozora.file.asset.mapper.FileObjectMapper;
import com.nep.yozora.file.asset.model.dto.PresignUploadRequest;
import com.nep.yozora.file.asset.model.entity.FileObject;
import com.nep.yozora.file.asset.model.vo.FileObjectVO;
import com.nep.yozora.file.asset.model.vo.PresignUploadVO;
import com.nep.yozora.file.common.enums.FileType;
import com.nep.yozora.file.common.storage.ObjectStorageService;
import com.nep.yozora.file.common.storage.model.PresignedUploadResult;
import com.nep.yozora.file.common.storage.model.StoredObjectMeta;
import com.nep.yozora.file.common.support.FileContentInspector;
import com.nep.yozora.file.config.properties.FileProperties;

@ExtendWith(MockitoExtension.class)
class FileUploadServiceTest {

    @Mock
    private FileObjectMapper fileObjectMapper;
    @Mock
    private ObjectStorageService objectStorageService;
    @Mock
    private FileContentInspector fileContentInspector;
    @Mock
    private IdentifierGenerator identifierGenerator;

    private FileUploadService fileUploadService;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), FileObject.class);
    }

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
        fileUploadService = new FileUploadService(
                fileObjectMapper, objectStorageService, fileContentInspector, properties, identifierGenerator);
    }

    @Test
    void presignUploadRejectsPrivateVisibilityForNormalUser() {
        AuthAccount user = new AuthAccount(1001L, AccountType.USER, "USER");
        PresignUploadRequest request = new PresignUploadRequest("avatar.png", "image/png", 1024L, FileVisibility.PRIVATE);

        assertThatThrownBy(() -> fileUploadService.presignUpload(request, user))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(ApiCode.FORBIDDEN);
        verify(fileObjectMapper, never()).insert(any(FileObject.class));
    }

    @Test
    void presignUploadCreatesUploadingRecordInStagingBucket() {
        AuthAccount user = new AuthAccount(1001L, AccountType.USER, "USER");
        PresignUploadRequest request = new PresignUploadRequest("avatar.png", "image/png", 1024L, FileVisibility.PUBLIC);
        when(identifierGenerator.nextId(any())).thenReturn(5001L);
        when(objectStorageService.presignPutObject(eq("yozora-private"), any(), eq("image/png"), eq(1024L)))
                .thenReturn(new PresignedUploadResult("http://s3/upload", Map.of(), TimeUtils.utcNow().plusMinutes(15)));

        PresignUploadVO vo = fileUploadService.presignUpload(request, user);

        assertThat(vo.fileId()).isEqualTo("5001");
        ArgumentCaptor<String> stagingKeyCaptor = ArgumentCaptor.forClass(String.class);
        verify(objectStorageService).presignPutObject(
                eq("yozora-private"), stagingKeyCaptor.capture(), eq("image/png"), eq(1024L));
        ArgumentCaptor<FileObject> fileCaptor = ArgumentCaptor.forClass(FileObject.class);
        verify(fileObjectMapper).insert(fileCaptor.capture());
        FileObject inserted = fileCaptor.getValue();
        assertThat(inserted.getStatus()).isEqualTo(FileStatus.UPLOADING);
        assertThat(inserted.getBucket()).isEqualTo("yozora-public");
        assertThat(stagingKeyCaptor.getValue()).isEqualTo("staging/" + inserted.getObjectKey());
    }

    @Test
    void completeUploadMarksFailedWhenMagicInspectionRejectsContent() {
        AuthAccount user = new AuthAccount(1001L, AccountType.USER, "USER");
        FileObject uploading = buildUploadingFile(5001L, user);
        when(fileObjectMapper.selectById(5001L)).thenReturn(uploading);
        when(objectStorageService.headObject(eq("yozora-private"), any()))
                .thenReturn(Optional.of(new StoredObjectMeta(2048L, "image/png", "\"etag-1\"")));
        when(fileContentInspector.inspectAndVerify(eq("yozora-private"), any(), eq(FileType.PNG), eq("\"etag-1\"")))
                .thenThrow(new BusinessException(FileApiCode.FILE_CONTENT_INVALID));
        when(fileObjectMapper.update(eq(null), any())).thenReturn(1);

        assertThatThrownBy(() -> fileUploadService.completeUpload(5001L, user))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(FileApiCode.FILE_CONTENT_INVALID);
        verify(objectStorageService, never()).copyObject(any(), any(), any(), any(), any(), any());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<LambdaUpdateWrapper<FileObject>> updateCaptor = ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(fileObjectMapper).update(eq(null), updateCaptor.capture());
        LambdaUpdateWrapper<FileObject> updateWrapper = updateCaptor.getValue();
        assertThat(updateWrapper.getSqlSet()).contains("status");
        assertThat(updateWrapper.getSqlSegment()).contains("id", "status");
        assertThat(updateWrapper.getParamNameValuePairs().values())
                .contains(5001L, FileStatus.UPLOADING, FileStatus.FAILED);
    }

    @Test
    void completeUploadCopiesAndTransitionsFileToAvailable() {
        AuthAccount user = new AuthAccount(1001L, AccountType.USER, "USER");
        FileObject uploading = buildUploadingFile(5002L, user);
        when(fileObjectMapper.selectById(5002L)).thenReturn(uploading);
        when(objectStorageService.headObject(eq("yozora-private"), any()))
                .thenReturn(Optional.of(new StoredObjectMeta(2048L, "image/png", "\"etag-src\"")));
        when(fileContentInspector.inspectAndVerify(eq("yozora-private"), any(), eq(FileType.PNG), eq("\"etag-src\"")))
                .thenReturn(FileType.PNG);
        when(objectStorageService.copyObject(
                eq("yozora-private"), any(), eq("yozora-public"), eq("images/5002.png"), eq("image/png"), eq("\"etag-src\"")))
                .thenReturn("\"etag-dst\"");
        when(fileObjectMapper.update(eq(null), any())).thenReturn(1);
        when(objectStorageService.resolveAccessUrl(
                FileStatus.AVAILABLE, FileVisibility.PUBLIC, "yozora-public", "images/5002.png", false))
                .thenReturn("http://localhost:9000/yozora-public/images/5002.png");

        FileObjectVO result = fileUploadService.completeUpload(5002L, user);

        assertThat(result.status()).isEqualTo(FileStatus.AVAILABLE);
        assertThat(result.url()).isEqualTo("http://localhost:9000/yozora-public/images/5002.png");
    }

    @Test
    void completeUploadMarksExpiredWhenPresignWindowElapsed() {
        AuthAccount user = new AuthAccount(1001L, AccountType.USER, "USER");
        FileObject expired = buildUploadingFile(5003L, user);
        expired.setExpiresAt(TimeUtils.utcNow().minusMinutes(1));
        when(fileObjectMapper.selectById(5003L)).thenReturn(expired);
        when(fileObjectMapper.update(eq(null), any())).thenReturn(1);

        assertThatThrownBy(() -> fileUploadService.completeUpload(5003L, user))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(FileApiCode.FILE_UPLOAD_EXPIRED);
        verify(objectStorageService, never()).headObject(any(), any());
    }

    private static FileObject buildUploadingFile(Long id, AuthAccount owner) {
        FileObject file = new FileObject();
        file.setId(id);
        file.setCategory(FileCategory.IMAGE);
        file.setVisibility(FileVisibility.PUBLIC);
        file.setBucket("yozora-public");
        file.setObjectKey("images/" + id + ".png");
        file.setOriginalName("cover.png");
        file.setContentType("image/png");
        file.setFileSize(2048L);
        file.setStatus(FileStatus.UPLOADING);
        file.setUploaderId(owner.accountId());
        file.setUploaderType(owner.accountType());
        file.setExpiresAt(TimeUtils.utcNow().plusMinutes(10));
        return file;
    }
}
