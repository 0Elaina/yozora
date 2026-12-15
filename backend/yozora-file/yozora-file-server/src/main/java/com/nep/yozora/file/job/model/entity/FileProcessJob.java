package com.nep.yozora.file.job.model.entity;

import java.time.OffsetDateTime;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.nep.yozora.common.mybatis.handler.PgJsonbTypeHandler;
import com.nep.yozora.file.api.model.enums.FileJobStatus;
import com.nep.yozora.file.api.model.enums.FileJobType;

import lombok.Getter;
import lombok.Setter;
import tools.jackson.databind.JsonNode;

/**
 * 文件异步处理任务实体，映射 file_process_jobs 表
 */
@Getter
@Setter
@TableName(value = "file_process_jobs", autoResultMap = true)
public class FileProcessJob {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private FileJobType jobType;
    private Long sourceFileId;
    private String specKey;
    private String idempotencyKey;
    private FileJobStatus status;
    private Integer attemptCount;
    private String outputBucket;
    private String outputPrefix;

    @TableField(typeHandler = PgJsonbTypeHandler.class)
    private JsonNode result;

    private String errorMessage;
    private OffsetDateTime startedAt;
    private OffsetDateTime finishedAt;
    private OffsetDateTime deletedAt;
    private OffsetDateTime purgedAt;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}

