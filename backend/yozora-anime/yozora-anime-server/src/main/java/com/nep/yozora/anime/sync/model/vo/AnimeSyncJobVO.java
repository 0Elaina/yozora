package com.nep.yozora.anime.sync.model.vo;

import java.time.OffsetDateTime;

import com.nep.yozora.anime.sync.model.entity.AnimeSyncJob;
import com.nep.yozora.anime.sync.model.enums.ExternalSource;
import com.nep.yozora.anime.sync.model.enums.SyncJobStatus;
import com.nep.yozora.anime.sync.model.enums.SyncJobType;
import com.nep.yozora.anime.sync.model.enums.SyncMode;
import com.nep.yozora.anime.sync.model.enums.SyncTriggerSource;

import lombok.Builder;

/**
 * 批量/定时同步任务列表摘要视图
 */
@Builder
public record AnimeSyncJobVO(
        String id,
        SyncJobType jobType,
        ExternalSource source,
        SyncTriggerSource triggerSource,
        SyncMode syncMode,
        SyncJobStatus status,
        int totalCount,
        int processedCount,
        int succeededCount,
        int failedCount,
        int skippedCount,
        String errorMessage,
        String operatorId,
        OffsetDateTime startedAt,
        OffsetDateTime finishedAt,
        OffsetDateTime createdAt) {

    public static AnimeSyncJobVO of(AnimeSyncJob job) {
        return AnimeSyncJobVO.builder()
                .id(String.valueOf(job.getId()))
                .jobType(job.getJobType())
                .source(job.getSource())
                .triggerSource(job.getTriggerSource())
                .syncMode(job.getSyncMode())
                .status(job.getStatus())
                .totalCount(job.getTotalCount() != null ? job.getTotalCount() : 0)
                .processedCount(job.getProcessedCount() != null ? job.getProcessedCount() : 0)
                .succeededCount(job.getSucceededCount() != null ? job.getSucceededCount() : 0)
                .failedCount(job.getFailedCount() != null ? job.getFailedCount() : 0)
                .skippedCount(job.getSkippedCount() != null ? job.getSkippedCount() : 0)
                .errorMessage(job.getErrorMessage())
                .operatorId(job.getOperatorId() != null ? String.valueOf(job.getOperatorId()) : null)
                .startedAt(job.getStartedAt())
                .finishedAt(job.getFinishedAt())
                .createdAt(job.getCreatedAt())
                .build();
    }
}
