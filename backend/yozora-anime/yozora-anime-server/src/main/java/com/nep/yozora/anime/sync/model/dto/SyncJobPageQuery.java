package com.nep.yozora.anime.sync.model.dto;

import com.nep.yozora.anime.sync.model.enums.SyncJobStatus;
import com.nep.yozora.anime.sync.model.enums.SyncJobType;
import com.nep.yozora.anime.sync.model.enums.SyncTriggerSource;
import com.nep.yozora.common.core.request.PageQuery;

import lombok.Getter;
import lombok.Setter;

/**
 * 同步任务分页查询参数
 */
@Getter
@Setter
public class SyncJobPageQuery extends PageQuery {

    private SyncJobType jobType;
    private SyncTriggerSource triggerSource;
    private SyncJobStatus status;
}
