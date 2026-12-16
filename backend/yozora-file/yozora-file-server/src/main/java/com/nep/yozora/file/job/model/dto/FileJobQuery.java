package com.nep.yozora.file.job.model.dto;

import com.nep.yozora.common.core.request.PageQuery;
import com.nep.yozora.file.api.model.enums.FileJobStatus;
import com.nep.yozora.file.api.model.enums.FileJobType;

import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;

/**
 * 管理端文件处理任务分页查询参数
 */
@Getter
@Setter
public class FileJobQuery extends PageQuery {
    private FileJobStatus status;
    private FileJobType jobType;

    @Positive(message = "源文件 ID 必须大于 0")
    private Long sourceFileId;
}
