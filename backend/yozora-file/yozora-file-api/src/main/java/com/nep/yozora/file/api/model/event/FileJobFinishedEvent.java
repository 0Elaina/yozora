package com.nep.yozora.file.api.model.event;

import java.time.OffsetDateTime;

import com.nep.yozora.file.api.model.dto.FileJobDTO;
import com.nep.yozora.file.api.model.dto.FileJobResult;
import com.nep.yozora.file.api.model.enums.FileJobStatus;
import com.nep.yozora.file.api.model.enums.FileJobType;

import lombok.Builder;

@Builder
public record FileJobFinishedEvent(
        Long jobId,
        FileJobType jobType,
        Long sourceFileId,
        FileJobStatus status,
        FileJobResult result,
        String errorMessage,
        OffsetDateTime finishedAt) {

    /**
     * 从文件处理任务内部视图构造终态事件
     *
     * @param job 文件处理任务视图
     * @return 文件处理任务终态事件
     */
    public static FileJobFinishedEvent of(FileJobDTO job) {
        return builder()
                .jobId(job.id())
                .jobType(job.jobType())
                .sourceFileId(job.sourceFileId())
                .status(job.status())
                .result(job.result())
                .errorMessage(job.errorMessage())
                .finishedAt(job.finishedAt())
                .build();
    }
}
