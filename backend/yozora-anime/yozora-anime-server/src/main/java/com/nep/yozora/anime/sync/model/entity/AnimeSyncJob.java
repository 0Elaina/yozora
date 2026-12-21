package com.nep.yozora.anime.sync.model.entity;

import java.time.OffsetDateTime;
import java.util.List;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.nep.yozora.anime.sync.model.enums.ExternalSource;
import com.nep.yozora.anime.sync.model.enums.SyncJobStatus;
import com.nep.yozora.anime.sync.model.enums.SyncJobType;
import com.nep.yozora.anime.sync.model.enums.SyncMode;
import com.nep.yozora.anime.sync.model.enums.SyncTriggerSource;
import com.nep.yozora.common.mybatis.handler.PgJsonbTypeHandler;

import lombok.Getter;
import lombok.Setter;

/**
 * 番剧批量导入与同步任务实体，映射 anime_sync_jobs 表
 */
@Getter
@Setter
@TableName(value = "anime_sync_jobs", autoResultMap = true)
public class AnimeSyncJob {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private SyncJobType jobType;
    private ExternalSource source;
    private SyncTriggerSource triggerSource;
    private SyncMode syncMode;
    private SyncJobStatus status;

    private Integer totalCount;
    private Integer processedCount;
    private Integer succeededCount;
    private Integer failedCount;
    private Integer skippedCount;

    @TableField(typeHandler = PgJsonbTypeHandler.class)
    private List<AnimeSyncJobItemResult> results;

    private String errorMessage;
    private Long operatorId;
    private OffsetDateTime startedAt;
    private OffsetDateTime finishedAt;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}
