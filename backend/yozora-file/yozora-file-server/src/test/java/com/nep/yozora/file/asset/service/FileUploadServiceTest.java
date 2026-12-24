package com.nep.yozora.file.asset.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.util.unit.DataSize;

import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.context.AuthAccount;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.redis.helper.RedisHelper;
import com.nep.yozora.file.api.constants.FileApiCode;
import com.nep.yozora.file.api.model.enums.FileCategory;
import com.nep.yozora.file.api.model.enums.FileStatus;
import com.nep.yozora.file.api.model.enums.FileVisibility;
import com.nep.yozora.file.asset.mapper.FileObjectMapper;
import com.nep.yozora.file.asset.model.dto.PendingUploadTicket;
import com.nep.yozora.file.asset.model.dto.PresignUploadRequest;
import com.nep.yozora.file.asset.model.entity.FileObject;
import com.nep.yozora.file.asset.model.vo.FileObjectVO;
import com.nep.yozora.file.asset.model.vo.PresignUploadVO;
import com.nep.yozora.file.common.constants.FileRedisConstants;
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
    private RedisHelper redisHelper;
    @Mock
    private IdentifierGenerator identifierGenerator;

    private FileUploadService fileUploadService;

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
                fileObjectMapper, objectStorageService, fileContentInspector, redisHelper, properties, identifierGenerator);
    }

    @Test
    void presignUploadRejectsPrivateVisibilityForNormalUser() {
        AuthAccount user = new AuthAccount(1001L, AccountType.USER, "USER");
        PresignUploadRequest request = new PresignUploadRequest("avatar.png", "image/png", 1024L, FileVisibility.PRIVATE);

        assertThatThrownBy(() -> fileUploadService.presignUpload(request, user))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(ApiCode.FORBIDDEN);
        verify(redisHelper, never()).setJson(any(), any(), any());
        verify(fileObjectMapper, never()).insert(any(FileObject.class));
    }

    @Test
    void presignUploadStoresPendingTicketInRedisWithoutDatabaseInsert() {
        AuthAccount user = new AuthAccount(1001L, AccountType.USER, "USER");
        PresignUploadRequest request = new PresignUploadRequest("avatar.png", "image/png", 1024L, FileVisibility.PUBLIC);
        when(identifierGenerator.nextId(any())).thenReturn(5001L);
        when(objectStorageService.presignPutObject(eq("yozora-private"), any(), eq("image/png"), eq(1024L)))
                .thenReturn(new PresignedUploadResult("http://s3/upload", Map.of(), TimeUtils.utcNow().plusMinutes(15)));

        PresignUploadVO vo = fileUploadService.presignUpload(request, user);

        assertThat(vo.fileId()).isEqualTo("5001");
        verify(fileObjectMapper, never()).insert(any(FileObject.class));

        ArgumentCaptor<String> stagingKeyCaptor = ArgumentCaptor.forClass(String.class);
        verify(objectStorageService).presignPutObject(
                eq("yozora-private"), stagingKeyCaptor.capture(), eq("image/png"), eq(1024L));

        ArgumentCaptor<PendingUploadTicket> ticketCaptor = ArgumentCaptor.forClass(PendingUploadTicket.class);
        verify(redisHelper).setJson(
                eq(FileRedisConstants.uploadTicketKey(5001L)),
                ticketCaptor.capture(),
                eq(Duration.ofMinutes(15)));
        PendingUploadTicket ticket = ticketCaptor.getValue();
        assertThat(ticket.bucket()).isEqualTo("yozora-public");
        assertThat(stagingKeyCaptor.getValue()).isEqualTo("staging/" + ticket.objectKey());
    }

    @Test
    void completeUploadDeletesTicketWithoutInsertingFileWhenMagicInspectionRejects() {
        AuthAccount user = new AuthAccount(1001L, AccountType.USER, "USER");
        PendingUploadTicket ticket = buildTicket(5001L, user, TimeUtils.utcNow().plusMinutes(10));
        String ticketKey = FileRedisConstants.uploadTicketKey(5001L);
        when(fileObjectMapper.selectById(5001L)).thenReturn(null);
        when(redisHelper.getJson(ticketKey, PendingUploadTicket.class)).thenReturn(Optional.of(ticket));
        when(objectStorageService.headObject(eq("yozora-private"), any()))
                .thenReturn(Optional.of(new StoredObjectMeta(2048L, "image/png", "\"etag-1\"")));
        when(fileContentInspector.inspectAndVerify(eq("yozora-private"), any(), eq(FileType.PNG), eq("\"etag-1\"")))
                .thenThrow(new BusinessException(FileApiCode.FILE_CONTENT_INVALID));

        assertThatThrownBy(() -> fileUploadService.completeUpload(5001L, user))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(FileApiCode.FILE_CONTENT_INVALID);
        verify(objectStorageService, never()).copyObject(any(), any(), any(), any(), any(), any());
        verify(fileObjectMapper, never()).insert(any(FileObject.class));
        verify(redisHelper).delete(ticketKey);
    }

    @Test
    void completeUploadCopiesToUniqueCandidateKeyAndInsertsAvailableFile() {
        AuthAccount user = new AuthAccount(1001L, AccountType.USER, "USER");
        PendingUploadTicket ticket = buildTicket(5002L, user, TimeUtils.utcNow().plusMinutes(10));
        String ticketKey = FileRedisConstants.uploadTicketKey(5002L);
        when(fileObjectMapper.selectById(5002L)).thenReturn(null);
        when(redisHelper.getJson(ticketKey, PendingUploadTicket.class)).thenReturn(Optional.of(ticket));
        when(objectStorageService.headObject(eq("yozora-private"), any()))
                .thenReturn(Optional.of(new StoredObjectMeta(2048L, "image/png", "\"etag-src\"")));
        when(fileContentInspector.inspectAndVerify(eq("yozora-private"), any(), eq(FileType.PNG), eq("\"etag-src\"")))
                .thenReturn(FileType.PNG);
        when(objectStorageService.copyObject(
                eq("yozora-private"), any(), eq("yozora-public"), anyString(), eq("image/png"), eq("\"etag-src\"")))
                .thenReturn("\"etag-dst\"");
        when(objectStorageService.resolveAccessUrl(
                eq(FileStatus.AVAILABLE), eq(FileVisibility.PUBLIC), eq("yozora-public"), anyString(), eq(false)))
                .thenReturn("http://localhost:9000/yozora-public/images/candidate.png");

        FileObjectVO result = fileUploadService.completeUpload(5002L, user);

        assertThat(result.status()).isEqualTo(FileStatus.AVAILABLE);
        assertThat(result.url()).isEqualTo("http://localhost:9000/yozora-public/images/candidate.png");

        ArgumentCaptor<String> targetKeyCaptor = ArgumentCaptor.forClass(String.class);
        verify(objectStorageService).copyObject(
                eq("yozora-private"), any(), eq("yozora-public"), targetKeyCaptor.capture(), eq("image/png"), eq("\"etag-src\""));
        assertThat(targetKeyCaptor.getValue()).matches("^images/\\d{4}/\\d{2}/[0-9a-f]{32}\\.png$");

        ArgumentCaptor<FileObject> insertedCaptor = ArgumentCaptor.forClass(FileObject.class);
        verify(fileObjectMapper).insert(insertedCaptor.capture());
        assertThat(insertedCaptor.getValue().getObjectKey()).isEqualTo(targetKeyCaptor.getValue());
        assertThat(insertedCaptor.getValue().getStatus()).isEqualTo(FileStatus.AVAILABLE);
        assertThat(insertedCaptor.getValue().getEtag()).isEqualTo("etag-dst");
        verify(redisHelper).delete(ticketKey);
    }

    @Test
    void completeUploadCleansOnlyLosingCandidateKeyOnConcurrentDuplicateKey() {
        AuthAccount user = new AuthAccount(1001L, AccountType.USER, "USER");
        PendingUploadTicket ticket = buildTicket(5005L, user, TimeUtils.utcNow().plusMinutes(10));
        String ticketKey = FileRedisConstants.uploadTicketKey(5005L);
        FileObject winner = new FileObject();
        winner.setId(5005L);
        winner.setBucket("yozora-public");
        winner.setObjectKey("images/2026/12/winnerkey.png");
        winner.setStatus(FileStatus.AVAILABLE);
        winner.setVisibility(FileVisibility.PUBLIC);
        winner.setUploaderId(1001L);
        winner.setUploaderType(AccountType.USER);

        when(fileObjectMapper.selectById(5005L)).thenReturn(null, winner);
        when(redisHelper.getJson(ticketKey, PendingUploadTicket.class)).thenReturn(Optional.of(ticket));
        when(objectStorageService.headObject(eq("yozora-private"), any()))
                .thenReturn(Optional.of(new StoredObjectMeta(2048L, "image/png", "\"etag-src\"")));
        when(fileContentInspector.inspectAndVerify(eq("yozora-private"), any(), eq(FileType.PNG), eq("\"etag-src\"")))
                .thenReturn(FileType.PNG);
        when(objectStorageService.copyObject(
                eq("yozora-private"), any(), eq("yozora-public"), anyString(), eq("image/png"), eq("\"etag-src\"")))
                .thenReturn("\"etag-dst\"");
        when(fileObjectMapper.insert(any(FileObject.class))).thenThrow(new DuplicateKeyException("dup"));
        when(objectStorageService.resolveAccessUrl(
                FileStatus.AVAILABLE, FileVisibility.PUBLIC, "yozora-public", "images/2026/12/winnerkey.png", false))
                .thenReturn("http://localhost:9000/yozora-public/images/2026/12/winnerkey.png");

        FileObjectVO result = fileUploadService.completeUpload(5005L, user);

        assertThat(result.url()).isEqualTo("http://localhost:9000/yozora-public/images/2026/12/winnerkey.png");
        ArgumentCaptor<String> copiedKeyCaptor = ArgumentCaptor.forClass(String.class);
        verify(objectStorageService).copyObject(
                eq("yozora-private"), any(), eq("yozora-public"), copiedKeyCaptor.capture(), eq("image/png"), eq("\"etag-src\""));
        verify(objectStorageService).deleteObjectQuietly("yozora-public", copiedKeyCaptor.getValue());
        verify(objectStorageService, never()).deleteObjectQuietly("yozora-public", "images/2026/12/winnerkey.png");
        verify(redisHelper).delete(ticketKey);
    }

    @Test
    void completeUploadCleansUnadoptedCandidateWhenDatabaseInsertFailsAndRowAbsent() {
        AuthAccount user = new AuthAccount(1001L, AccountType.USER, "USER");
        PendingUploadTicket ticket = buildTicket(5004L, user, TimeUtils.utcNow().plusMinutes(10));
        String ticketKey = FileRedisConstants.uploadTicketKey(5004L);
        when(fileObjectMapper.selectById(5004L)).thenReturn(null, (FileObject) null);
        when(redisHelper.getJson(ticketKey, PendingUploadTicket.class)).thenReturn(Optional.of(ticket));
        when(objectStorageService.headObject(eq("yozora-private"), any()))
                .thenReturn(Optional.of(new StoredObjectMeta(2048L, "image/png", "\"etag-src\"")));
        when(fileContentInspector.inspectAndVerify(eq("yozora-private"), any(), eq(FileType.PNG), eq("\"etag-src\"")))
                .thenReturn(FileType.PNG);
        when(objectStorageService.copyObject(
                eq("yozora-private"), any(), eq("yozora-public"), anyString(), eq("image/png"), eq("\"etag-src\"")))
                .thenReturn("\"etag-dst\"");
        when(fileObjectMapper.insert(any(FileObject.class)))
                .thenThrow(new IllegalStateException("constraint failure"));

        assertThatThrownBy(() -> fileUploadService.completeUpload(5004L, user))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("constraint failure");
        ArgumentCaptor<String> copiedKeyCaptor = ArgumentCaptor.forClass(String.class);
        verify(objectStorageService).copyObject(
                eq("yozora-private"), any(), eq("yozora-public"), copiedKeyCaptor.capture(), eq("image/png"), eq("\"etag-src\""));
        verify(objectStorageService).deleteObjectQuietly("yozora-public", copiedKeyCaptor.getValue());
        verify(redisHelper, never()).delete(ticketKey);
    }

    @Test
    void completeUploadPreservesCandidateObjectWhenDatabaseOutcomeUnknown() {
        AuthAccount user = new AuthAccount(1001L, AccountType.USER, "USER");
        PendingUploadTicket ticket = buildTicket(5006L, user, TimeUtils.utcNow().plusMinutes(10));
        String ticketKey = FileRedisConstants.uploadTicketKey(5006L);
        when(fileObjectMapper.selectById(5006L))
                .thenReturn(null)
                .thenThrow(new IllegalStateException("db unreachable"));
        when(redisHelper.getJson(ticketKey, PendingUploadTicket.class)).thenReturn(Optional.of(ticket));
        when(objectStorageService.headObject(eq("yozora-private"), any()))
                .thenReturn(Optional.of(new StoredObjectMeta(2048L, "image/png", "\"etag-src\"")));
        when(fileContentInspector.inspectAndVerify(eq("yozora-private"), any(), eq(FileType.PNG), eq("\"etag-src\"")))
                .thenReturn(FileType.PNG);
        when(objectStorageService.copyObject(
                eq("yozora-private"), any(), eq("yozora-public"), anyString(), eq("image/png"), eq("\"etag-src\"")))
                .thenReturn("\"etag-dst\"");
        when(fileObjectMapper.insert(any(FileObject.class)))
                .thenThrow(new IllegalStateException("commit timeout"));

        assertThatThrownBy(() -> fileUploadService.completeUpload(5006L, user))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("commit timeout");
        verify(objectStorageService, never()).deleteObjectQuietly(anyString(), anyString());
        verify(redisHelper, never()).delete(ticketKey);
    }

    @Test
    void completeUploadRejectsWhenTicketExpiredOrMissing() {
        AuthAccount user = new AuthAccount(1001L, AccountType.USER, "USER");
        String ticketKey = FileRedisConstants.uploadTicketKey(5003L);
        when(fileObjectMapper.selectById(5003L)).thenReturn(null);
        when(redisHelper.getJson(ticketKey, PendingUploadTicket.class)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> fileUploadService.completeUpload(5003L, user))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(FileApiCode.FILE_UPLOAD_EXPIRED);
        verify(objectStorageService, never()).headObject(any(), any());
    }

    private static PendingUploadTicket buildTicket(Long id, AuthAccount owner, java.time.OffsetDateTime expiresAt) {
        return new PendingUploadTicket(
                id,
                FileCategory.IMAGE,
                FileVisibility.PUBLIC,
                "yozora-public",
                "images/" + id + ".png",
                "cover.png",
                "image/png",
                2048L,
                owner.accountId(),
                owner.accountType(),
                expiresAt);
    }
}
