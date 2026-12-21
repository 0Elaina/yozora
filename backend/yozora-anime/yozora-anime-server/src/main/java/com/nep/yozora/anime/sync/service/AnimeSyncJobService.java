package com.nep.yozora.anime.sync.service;

import com.nep.yozora.anime.sync.model.dto.BatchImportAnimeRequest;
import com.nep.yozora.anime.sync.model.dto.BatchSyncAnimeRequest;
import com.nep.yozora.anime.sync.model.dto.SyncJobPageQuery;
import com.nep.yozora.anime.sync.model.vo.AnimeSyncJobDetailVO;
import com.nep.yozora.anime.sync.model.vo.AnimeSyncJobVO;
import com.nep.yozora.common.core.response.PageResult;

/**
 * 番剧批量导入、批量同步与定时追更任务编排服务
 */
public interface AnimeSyncJobService {

    AnimeSyncJobVO submitBatchImport(BatchImportAnimeRequest request);

    AnimeSyncJobVO submitBatchSync(BatchSyncAnimeRequest request);

    void runScheduledSync();

    PageResult<AnimeSyncJobVO> pageJobs(SyncJobPageQuery query);

    AnimeSyncJobDetailVO getJobDetail(Long jobId);
}
