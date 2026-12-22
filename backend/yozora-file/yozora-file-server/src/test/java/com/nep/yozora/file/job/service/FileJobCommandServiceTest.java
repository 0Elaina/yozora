package com.nep.yozora.file.job.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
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
import org.springframework.util.unit.DataSize;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.file.api.constants.FileApiCode;
import com.nep.yozora.file.api.model.dto.CreateFileJobRequest;
import com.nep.yozora.file.api.model.dto.FileClaimItem;
import com.nep.yozora.file.api.model.dto.FileJobDTO;
import com.nep.yozora.file.api.model.enums.FileCategory;
import com.nep.yozora.file.api.model.enums.FileJobStatus;
import com.nep.yozora.file.api.model.enums.FileJobType;
import com.nep.yozora.file.api.model.enums.FileVisibility;
import com.nep.yozora.file.asset.mapper.FileObjectMapper;
import com.nep.yozora.file.asset.model.entity.FileObject;
import com.nep.yozora.file.asset.service.FileAssetService;
import com.nep.yozora.file.config.properties.FileJobProperties;
import com.nep.yozora.file.config.properties.FileProperties;
import com.nep.yozora.file.job.mapper.FileProcessJobMapper;
import com.nep.yozora.file.job.model.entity.FileProcessJob;
import com.nep.yozora.file.job.support.FileJobSupport;

@ExtendWith(MockitoExtension.class)
class FileJobCommandServiceTest {

    @Mock
    private FileProcessJobMapper fileProcessJobMapper;
    @Mock
    private FileObjectMapper fileObjectMapper;
    @Mock
    private FileAssetService fileAssetService;
    @Mock
    private FileJobSupport fileJobSupport;
    @Mock
    private IdentifierGenerator identifierGenerator;
    @Mock
    private TransactionTemplate transactionTemplate;

    private FileJobCommandService fileJobCommandService;

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, FileProcessJob.class);
        TableInfoHelper.initTableInfo(assistant, FileObject.class);
    }

    @BeforeEach
    void setUp() {
        FileProperties fileProperties = new FileProperties(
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
        FileJobProperties jobProperties = new FileJobProperties(
                new FileJobProperties.Transcode(
                        "hls-abr-v1",
                        "ffmpeg",
                        "ffprobe",
                        "/tmp/yozora-test",
                        1,
                        Duration.ofSeconds(60),
                        Duration.ofMinutes(60),
                        6,
                        "veryfast",
                        23,
                        List.of(new FileJobProperties.VideoRendition("720P", 720, 2800, 128))),
                new FileJobProperties.Cleanup(
                        false,
                        "0 0/15 * * * ?",
                        Duration.ofMinutes(30),
                        Duration.ofMinutes(90),
                        Duration.ofHours(24),
                        50));
        fileJobCommandService = new FileJobCommandService(
                fileProcessJobMapper,
                fileObjectMapper,
                fileAssetService,
                fileJobSupport,
                fileProperties,
                jobProperties,
                identifierGenerator,
                transactionTemplate);
    }

    @Test
    void createJobReturnsExistingJobOnIdempotencyKeyHit() {
        CreateFileJobRequest request = new CreateFileJobRequest(100L, FileJobType.VIDEO_HLS, " idem-key-1 ");
        FileJobDTO existing = FileJobDTO.builder().id(8001L).status(FileJobStatus.PENDING).build();
        when(fileJobSupport.findByKey("idem-key-1", 100L, FileJobType.VIDEO_HLS, "hls-abr-v1"))
                .thenReturn(existing);

        FileJobDTO result = fileJobCommandService.createJob(request);

        assertThat(result).isSameAs(existing);
        verify(fileAssetService, never()).batchClaimFiles(any());
        verify(fileProcessJobMapper, never()).insert(any(FileProcessJob.class));
    }

    @Test
    void createJobTranslatesActiveSpecDuplicateKeyToAlreadyRunning() {
        CreateFileJobRequest request = new CreateFileJobRequest(100L, FileJobType.VIDEO_HLS, "idem-new");
        when(fileJobSupport.findByKey("idem-new", 100L, FileJobType.VIDEO_HLS, "hls-abr-v1"))
                .thenReturn(null)
                .thenReturn(null);
        when(transactionTemplate.execute(any())).thenThrow(new DuplicateKeyException("active spec conflict"));

        assertThatThrownBy(() -> fileJobCommandService.createJob(request))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(FileApiCode.FILE_JOB_ALREADY_RUNNING);
    }

    @Test
    void createJobClaimsSourceInsertsJobAndDispatchesQuietly() {
        CreateFileJobRequest request = new CreateFileJobRequest(100L, FileJobType.VIDEO_HLS, "idem-ok");
        when(fileJobSupport.findByKey("idem-ok", 100L, FileJobType.VIDEO_HLS, "hls-abr-v1")).thenReturn(null);
        when(identifierGenerator.nextId(any())).thenReturn(8002L);
        when(transactionTemplate.execute(any())).thenAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            TransactionCallback<FileProcessJob> callback = invocation.getArgument(0);
            return callback.doInTransaction(null);
        });

        FileJobDTO result = fileJobCommandService.createJob(request);

        assertThat(result.id()).isEqualTo(8002L);
        assertThat(result.status()).isEqualTo(FileJobStatus.PENDING);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<FileClaimItem>> claimCaptor = ArgumentCaptor.forClass(List.class);
        verify(fileAssetService).batchClaimFiles(claimCaptor.capture());
        assertThat(claimCaptor.getValue()).containsExactly(
                new FileClaimItem(100L, FileCategory.VIDEO, FileVisibility.PRIVATE, null, null));
        verify(fileProcessJobMapper).insert(any(FileProcessJob.class));
        verify(fileJobSupport).dispatchQuietly(8002L, FileJobType.VIDEO_HLS);
    }

    @Test
    void retryJobRejectsNonFailedStatusAndDispatchesFailedJob() {
        FileProcessJob processingJob = new FileProcessJob();
        processingJob.setId(8010L);
        processingJob.setStatus(FileJobStatus.PROCESSING);
        when(fileProcessJobMapper.selectById(8010L)).thenReturn(processingJob);

        assertThatThrownBy(() -> fileJobCommandService.retryJob(8010L))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(FileApiCode.FILE_JOB_INVALID_STATUS);

        FileProcessJob failedJob = new FileProcessJob();
        failedJob.setId(8011L);
        failedJob.setSourceFileId(100L);
        failedJob.setJobType(FileJobType.VIDEO_HLS);
        failedJob.setStatus(FileJobStatus.FAILED);
        when(fileProcessJobMapper.selectById(8011L)).thenReturn(failedJob);
        when(fileObjectMapper.exists(any())).thenReturn(true);
        when(fileProcessJobMapper.update(eq(null), any())).thenReturn(1);

        fileJobCommandService.retryJob(8011L);

        verify(fileJobSupport).dispatchQuietly(8011L, FileJobType.VIDEO_HLS);
    }
}
