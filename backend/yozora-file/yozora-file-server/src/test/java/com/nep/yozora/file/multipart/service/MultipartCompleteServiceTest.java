package com.nep.yozora.file.multipart.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.unit.DataSize;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.context.AuthAccount;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.file.api.constants.FileApiCode;
import com.nep.yozora.file.api.model.enums.FileStatus;
import com.nep.yozora.file.api.model.enums.FileVisibility;
import com.nep.yozora.file.asset.model.entity.FileObject;
import com.nep.yozora.file.asset.model.vo.FileObjectVO;
import com.nep.yozora.file.asset.service.FileAssetService;
import com.nep.yozora.file.common.enums.FileType;
import com.nep.yozora.file.common.storage.MultipartStorageService;
import com.nep.yozora.file.common.storage.ObjectStorageService;
import com.nep.yozora.file.common.storage.model.StoredObjectMeta;
import com.nep.yozora.file.common.support.FileContentInspector;
import com.nep.yozora.file.config.properties.FileProperties;
import com.nep.yozora.file.multipart.mapper.FileUploadSessionMapper;
import com.nep.yozora.file.multipart.model.dto.CompleteMultipartUploadRequest;
import com.nep.yozora.file.multipart.model.dto.CompletedPartItem;
import com.nep.yozora.file.multipart.model.entity.FileUploadSession;
import com.nep.yozora.file.multipart.model.enums.UploadSessionStatus;
import com.nep.yozora.file.multipart.support.MultipartSessionSupport;

@ExtendWith(MockitoExtension.class)
class MultipartCompleteServiceTest {

    @Mock
    private FileUploadSessionMapper fileUploadSessionMapper;
    @Mock
    private MultipartStorageService multipartStorageService;
    @Mock
    private ObjectStorageService objectStorageService;
    @Mock
    private FileContentInspector fileContentInspector;
    @Mock
    private MultipartSessionSupport multipartSessionSupport;
    @Mock
    private IdentifierGenerator identifierGenerator;
    @Mock
    private TransactionTemplate transactionTemplate;
    @Mock
    private FileAssetService fileAssetService;

    private MultipartCompleteService multipartCompleteService;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), FileUploadSession.class);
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
        multipartCompleteService = new MultipartCompleteService(
                fileUploadSessionMapper,
                multipartStorageService,
                objectStorageService,
                fileContentInspector,
                multipartSessionSupport,
                properties,
                identifierGenerator,
                transactionTemplate,
                fileAssetService);
    }

    @Test
    void completeUploadDiscardsMergedObjectWhenSizeMismatchesDeclaredValue() {
        AuthAccount admin = new AuthAccount(1L, AccountType.ADMIN, "SUPER_ADMIN");
        FileUploadSession session = buildSession(900L, admin);
        CompleteMultipartUploadRequest request = new CompleteMultipartUploadRequest(
                List.of(new CompletedPartItem(1, "\"etag-part-1\"")));

        when(multipartSessionSupport.requireOwnedSession(900L, admin)).thenReturn(session);
        when(multipartStorageService.completeMultipartUpload(eq("yozora-private"), eq("videos/900.mp4"), eq("u-1"), any()))
                .thenReturn(Optional.of("\"merged\""));
        when(objectStorageService.headObject("yozora-private", "videos/900.mp4"))
                .thenReturn(Optional.of(new StoredObjectMeta(999L, "video/mp4", "\"merged\"")));

        assertThatThrownBy(() -> multipartCompleteService.completeUpload(900L, request, admin))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(FileApiCode.FILE_CONTENT_INVALID);
        verify(objectStorageService).deleteObjectQuietly("yozora-private", "videos/900.mp4");
        verify(multipartSessionSupport).markTerminalStatus(eq(900L), eq(UploadSessionStatus.FAILED), any());
    }

    @Test
    void completeUploadPersistsAssetAndReturnsPrivateUrlOnSuccess() {
        AuthAccount admin = new AuthAccount(1L, AccountType.ADMIN, "SUPER_ADMIN");
        FileUploadSession session = buildSession(901L, admin);
        CompleteMultipartUploadRequest request = new CompleteMultipartUploadRequest(
                List.of(new CompletedPartItem(1, "\"etag-part-1\"")));

        when(multipartSessionSupport.requireOwnedSession(901L, admin)).thenReturn(session);
        when(multipartStorageService.completeMultipartUpload(eq("yozora-private"), eq("videos/901.mp4"), eq("u-1"), any()))
                .thenReturn(Optional.of("\"merged\""));
        when(objectStorageService.headObject("yozora-private", "videos/901.mp4"))
                .thenReturn(Optional.of(new StoredObjectMeta(10_485_760L, "video/mp4", "\"merged\"")));
        when(fileContentInspector.inspectAndVerify("yozora-private", "videos/901.mp4", FileType.MP4, "\"merged\""))
                .thenReturn(FileType.MP4);
        when(identifierGenerator.nextId(any())).thenReturn(7001L);
        when(transactionTemplate.execute(any())).thenAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            TransactionCallback<FileObject> callback = invocation.getArgument(0);
            return callback.doInTransaction(null);
        });
        when(fileUploadSessionMapper.update(eq(null), any())).thenReturn(1);
        when(fileAssetService.createFile(any(FileObject.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(objectStorageService.resolveAccessUrl(
                FileStatus.AVAILABLE, FileVisibility.PRIVATE, "yozora-private", "videos/901.mp4", true))
                .thenReturn("http://signed-private-url");

        FileObjectVO result = multipartCompleteService.completeUpload(901L, request, admin);

        assertThat(result.id()).isEqualTo("7001");
        assertThat(result.status()).isEqualTo(FileStatus.AVAILABLE);
        assertThat(result.url()).isEqualTo("http://signed-private-url");
    }

    private static FileUploadSession buildSession(Long id, AuthAccount owner) {
        FileUploadSession session = new FileUploadSession();
        session.setId(id);
        session.setUploadId("u-1");
        session.setBucket("yozora-private");
        session.setObjectKey("videos/" + id + ".mp4");
        session.setOriginalName("ep1.mp4");
        session.setContentType("video/mp4");
        session.setFileSize(10_485_760L);
        session.setTotalParts(1);
        session.setStatus(UploadSessionStatus.INITIATED);
        session.setUploaderId(owner.accountId());
        session.setUploaderType(owner.accountType());
        session.setExpiresAt(TimeUtils.utcNow().plusHours(1));
        return session;
    }
}
