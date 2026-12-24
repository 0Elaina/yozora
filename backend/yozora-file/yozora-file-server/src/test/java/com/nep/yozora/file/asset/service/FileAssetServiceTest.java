package com.nep.yozora.file.asset.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.OffsetDateTime;
import java.util.List;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;

import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.file.api.constants.FileApiCode;
import com.nep.yozora.file.api.model.dto.FileClaimItem;
import com.nep.yozora.file.api.model.dto.FileObjectDTO;
import com.nep.yozora.file.api.model.enums.FileCategory;
import com.nep.yozora.file.api.model.enums.FileStatus;
import com.nep.yozora.file.api.model.enums.FileVisibility;
import com.nep.yozora.file.asset.mapper.FileObjectMapper;
import com.nep.yozora.file.asset.model.entity.FileObject;
import com.nep.yozora.file.common.storage.ObjectStorageService;

@ExtendWith(MockitoExtension.class)
class FileAssetServiceTest {

    @Mock
    private FileObjectMapper fileObjectMapper;
    @Mock
    private ObjectStorageService objectStorageService;

    private FileAssetService fileAssetService;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), FileObject.class);
    }

    @BeforeEach
    void setUp() {
        fileAssetService = new FileAssetService(fileObjectMapper, objectStorageService);
    }

    @Test
    void batchClaimFilesRejectsEntireBatchWhenValidFileMixedWithWrongOwner() {
        FileObject validFile = buildFile(199L, FileCategory.IMAGE, FileVisibility.PUBLIC, FileStatus.AVAILABLE, 1L, AccountType.ADMIN);
        FileObject wrongOwnerFile = buildFile(200L, FileCategory.IMAGE, FileVisibility.PUBLIC, FileStatus.AVAILABLE, 2L, AccountType.ADMIN);
        when(fileObjectMapper.selectByIdsForUpdate(List.of(199L, 200L)))
                .thenReturn(List.of(validFile, wrongOwnerFile));

        List<FileClaimItem> batch = List.of(
                new FileClaimItem(199L, FileCategory.IMAGE, FileVisibility.PUBLIC, 1L, AccountType.ADMIN),
                new FileClaimItem(200L, FileCategory.IMAGE, FileVisibility.PUBLIC, 1L, AccountType.ADMIN));

        assertThatThrownBy(() -> fileAssetService.batchClaimFiles(batch))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(FileApiCode.FILE_INVALID_STATUS);
        verify(fileObjectMapper, never()).update(eq(null), any());
    }

    @Test
    void batchClaimFilesLocksSortedIdsAndRefreshesBoundAtForAlreadyBoundFiles() {
        FileObject alreadyBound = buildFile(100L, FileCategory.IMAGE, FileVisibility.PUBLIC, FileStatus.AVAILABLE, 1L, AccountType.ADMIN);
        OffsetDateTime oldBoundAt = TimeUtils.utcNow().minusDays(1);
        alreadyBound.setBoundAt(oldBoundAt);
        when(fileObjectMapper.selectByIdsForUpdate(List.of(100L))).thenReturn(List.of(alreadyBound));

        FileClaimItem claim = new FileClaimItem(100L, FileCategory.IMAGE, FileVisibility.PUBLIC, 1L, AccountType.ADMIN);
        List<FileObjectDTO> result = fileAssetService.batchClaimFiles(List.of(claim, claim));

        assertThat(result).hasSize(1);
        assertThat(alreadyBound.getBoundAt()).isAfter(oldBoundAt);
        verify(fileObjectMapper).update(eq(null), any());
    }

    @Test
    void batchSoftDeleteFilesBeforeAppliesRequestedAtFence() {
        OffsetDateTime requestedAt = TimeUtils.utcNow().minusMinutes(3);
        fileAssetService.batchSoftDeleteFilesBefore(List.of(101L, 102L, 101L), requestedAt);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<LambdaUpdateWrapper<FileObject>> captor = ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(fileObjectMapper).update(eq(null), captor.capture());
        String sqlSegment = captor.getValue().getSqlSegment();
        assertThat(sqlSegment).contains("bound_at IS NULL OR bound_at <=");
        assertThat(captor.getValue().getParamNameValuePairs().values()).contains(requestedAt);
    }

    @Test
    void batchClaimFilesBindsUnboundAvailableFiles() {
        FileObject fileA = buildFile(101L, FileCategory.IMAGE, FileVisibility.PUBLIC, FileStatus.AVAILABLE, 2L, AccountType.USER);
        FileObject fileB = buildFile(102L, FileCategory.IMAGE, FileVisibility.PUBLIC, FileStatus.AVAILABLE, 2L, AccountType.USER);
        when(fileObjectMapper.selectByIdsForUpdate(List.of(101L, 102L))).thenReturn(List.of(fileA, fileB));

        List<FileObjectDTO> result = fileAssetService.batchClaimFiles(List.of(
                new FileClaimItem(102L, FileCategory.IMAGE, FileVisibility.PUBLIC, 2L, AccountType.USER),
                new FileClaimItem(101L, FileCategory.IMAGE, FileVisibility.PUBLIC, 2L, AccountType.USER)));

        assertThat(result).hasSize(2);
        verify(fileObjectMapper).update(eq(null), any());
    }

    private static FileObject buildFile(
            Long id,
            FileCategory category,
            FileVisibility visibility,
            FileStatus status,
            Long uploaderId,
            AccountType uploaderType) {
        FileObject file = new FileObject();
        file.setId(id);
        file.setCategory(category);
        file.setVisibility(visibility);
        file.setBucket("yozora-public");
        file.setObjectKey("assets/" + id);
        file.setContentType(category == FileCategory.IMAGE ? "image/png" : "video/mp4");
        file.setFileSize(1024L);
        file.setStatus(status);
        file.setUploaderId(uploaderId);
        file.setUploaderType(uploaderType);
        return file;
    }
}
