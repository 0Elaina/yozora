package com.nep.yozora.file.job.service;

import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.utils.StrUtils;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.file.api.constants.FileApiCode;
import com.nep.yozora.file.api.model.dto.CreateFileJobRequest;
import com.nep.yozora.file.api.model.dto.FileClaimItem;
import com.nep.yozora.file.api.model.dto.FileJobDTO;
import com.nep.yozora.file.api.model.enums.FileCategory;
import com.nep.yozora.file.api.model.enums.FileJobStatus;
import com.nep.yozora.file.api.model.enums.FileStatus;
import com.nep.yozora.file.asset.mapper.FileObjectMapper;
import com.nep.yozora.file.asset.model.entity.FileObject;
import com.nep.yozora.file.asset.service.FileAssetService;
import com.nep.yozora.file.common.utils.ObjectKeyUtils;
import com.nep.yozora.file.config.properties.FileJobProperties;
import com.nep.yozora.file.config.properties.FileProperties;
import com.nep.yozora.file.job.mapper.FileProcessJobMapper;
import com.nep.yozora.file.job.model.entity.FileProcessJob;
import com.nep.yozora.file.job.support.FileJobSupport;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class FileJobCommandService {
    private final FileProcessJobMapper fileProcessJobMapper;
    private final FileObjectMapper fileObjectMapper;
    private final FileAssetService fileAssetService;
    private final FileJobSupport fileJobSupport;
    private final FileProperties fileProperties;
    private final FileJobProperties fileJobProperties;
    private final IdentifierGenerator identifierGenerator;
    private final TransactionTemplate transactionTemplate;

    /**
     * 创建文件异步处理任务并触发调度
     * 支持幂等键复用、源文件认领、并发唯一约束冲突兜底及事务提交后消息投递
     *
     * @param request 创建文件任务请求参数
     * @return 创建或命中的文件处理任务信息
     */
    public FileJobDTO createJob(CreateFileJobRequest request) {
        // 规范化幂等键并按任务类型解析对应的处理规格标识
        String key = StrUtils.stripToNull(request.key());
        String specKey = switch (request.jobType()) {
            case VIDEO_HLS -> fileJobProperties.transcode().profile();
        };

        // 优先按幂等键查询已有任务，命中则直接复用返回
        FileJobDTO existing = fileJobSupport.findByKey(
                key,
                request.sourceFileId(),
                request.jobType(),
                specKey);
        if (existing != null) {
            return existing;
        }

        FileProcessJob createdJob;
        try {
            // 在事务内完成源文件认领与任务记录落库
            createdJob = transactionTemplate.execute(status -> {
                // 按任务类型构造认领项并认领源文件资产
                FileClaimItem claimItem = switch (request.jobType()) {
                    case VIDEO_HLS -> FileClaimItem.privateAsset(request.sourceFileId(), FileCategory.VIDEO);
                };
                fileAssetService.batchClaimFiles(List.of(claimItem));

                // 预生成任务主键与目标存储输出前缀并写入任务表
                OffsetDateTime now = TimeUtils.utcNow();
                FileProcessJob job = new FileProcessJob();
                long jobId = identifierGenerator.nextId(job).longValue();
                String outputPrefix = ObjectKeyUtils.generateJobOutputPrefix(
                        request.jobType(), jobId, now);

                job.setId(jobId);
                job.setJobType(request.jobType());
                job.setSourceFileId(request.sourceFileId());
                job.setSpecKey(specKey);
                job.setKey(key);
                job.setStatus(FileJobStatus.PENDING);
                job.setAttemptCount(0);
                job.setOutputBucket(fileProperties.storage().publicBucket());
                job.setOutputPrefix(outputPrefix);

                fileProcessJobMapper.insert(job);
                return job;
            });
        } catch (DuplicateKeyException ex) {
            // 并发写入触发唯一约束冲突时回查幂等键，命中则直接返回
            FileJobDTO hit = fileJobSupport.findByKey(
                    key,
                    request.sourceFileId(),
                    request.jobType(),
                    specKey);
            if (hit != null) {
                return hit;
            }
            // 非幂等键冲突说明同源文件同规格任务正在运行
            throw new BusinessException(FileApiCode.FILE_JOB_ALREADY_RUNNING);
        }

        // 事务提交后静默投递调度消息，投递失败时保留 PENDING 等待定时补投
        fileJobSupport.dispatchQuietly(createdJob.getId(), createdJob.getJobType());
        return createdJob.toDTO();
    }

    /**
     * 手动重试失败状态的文件处理任务
     * 校验任务与源文件状态后通过单条原子更新重置为待处理并重新投递调度消息
     *
     * @param jobId 文件处理任务主键标识
     */
    public void retryJob(Long jobId) {
        FileProcessJob job = fileProcessJobMapper.selectById(jobId);
        if (job == null || job.getDeletedAt() != null) {
            throw new BusinessException(FileApiCode.FILE_JOB_NOT_FOUND);
        }
        if (job.getStatus() != FileJobStatus.FAILED) {
            throw new BusinessException(FileApiCode.FILE_JOB_INVALID_STATUS, "仅失败状态的任务允许手动重试");
        }

        // 轻校验原片仍处于可用状态，避免对已删文件发起无效重跑
        boolean sourceAvailable = fileObjectMapper.exists(new LambdaQueryWrapper<FileObject>()
                .eq(FileObject::getId, job.getSourceFileId())
                .eq(FileObject::getStatus, FileStatus.AVAILABLE));
        if (!sourceAvailable) {
            throw new BusinessException(FileApiCode.FILE_INVALID_STATUS, "源文件不存在或已不可用，无法重试");
        }

        // 单条条件更新
        OffsetDateTime now = TimeUtils.utcNow();
        int updated;
        try {
            updated = fileProcessJobMapper.update(null, new LambdaUpdateWrapper<FileProcessJob>()
                    .eq(FileProcessJob::getId, jobId)
                    .eq(FileProcessJob::getStatus, FileJobStatus.FAILED)
                    .isNull(FileProcessJob::getDeletedAt)
                    .set(FileProcessJob::getStatus, FileJobStatus.PENDING)
                    .set(FileProcessJob::getErrorMessage, null)
                    .set(FileProcessJob::getStartedAt, null)
                    .set(FileProcessJob::getFinishedAt, null)
                    .set(FileProcessJob::getUpdatedAt, now));
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(FileApiCode.FILE_JOB_ALREADY_RUNNING);
        }

        if (updated == 0) {
            throw new BusinessException(FileApiCode.FILE_JOB_INVALID_STATUS, "任务状态已变更，请刷新后重试");
        }

        // 状态落库后静默重新投递调度消息，投递失败时保留 PENDING 等待定时补投
        fileJobSupport.dispatchQuietly(jobId, job.getJobType());
    }

    /**
     * 逻辑删除单个文件处理任务产物（幂等）
     *
     * @param jobId 文件处理任务主键标识
     */
    public void deleteJob(Long jobId) {
        FileProcessJob job = fileProcessJobMapper.selectById(jobId);
        if (job == null) {
            throw new BusinessException(FileApiCode.FILE_JOB_NOT_FOUND);
        }
        if (job.getDeletedAt() != null) {
            return;
        }
        batchDeleteJobs(List.of(jobId));
    }

    /**
     * 批量逻辑删除文件处理任务产物（去重并幂等跳过已删记录）
     *
     * @param jobIds 文件处理任务主键列表
     */
    public void batchDeleteJobs(List<Long> jobIds) {
        if (jobIds == null || jobIds.isEmpty()) {
            return;
        }

        List<Long> distinctIds = jobIds.stream().distinct().toList();
        OffsetDateTime now = TimeUtils.utcNow();
        int updated = fileProcessJobMapper.update(null, new LambdaUpdateWrapper<FileProcessJob>()
                .in(FileProcessJob::getId, distinctIds)
                .isNull(FileProcessJob::getDeletedAt)
                .set(FileProcessJob::getDeletedAt, now)
                .set(FileProcessJob::getUpdatedAt, now));
        log.info("批量逻辑删除文件处理任务完成: requestedCount={}, updatedCount={}", distinctIds.size(), updated);
    }
}
