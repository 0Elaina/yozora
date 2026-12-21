package com.nep.yozora.anime.sync.service;

import com.nep.yozora.anime.sync.model.dto.ImportAnimeRequest;
import com.nep.yozora.anime.sync.model.dto.SyncAnimeRequest;
import com.nep.yozora.anime.sync.model.vo.AnimeSyncResultVO;

/**
 * 番剧单部导入与单部增量同步核心服务（供单条管理接口、批量任务与定时追更共同复用）
 */
public interface AnimeSyncCoreService {

    AnimeSyncResultVO importAnime(ImportAnimeRequest request, Long operatorId);

    AnimeSyncResultVO syncAnime(Long animeId, SyncAnimeRequest request, Long operatorId);
}
