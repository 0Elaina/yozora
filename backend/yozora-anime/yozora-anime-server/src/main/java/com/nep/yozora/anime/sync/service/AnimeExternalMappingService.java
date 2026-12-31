package com.nep.yozora.anime.sync.service;

import com.nep.yozora.anime.sync.model.dto.SaveExternalMappingRequest;
import com.nep.yozora.anime.sync.model.dto.UpdateExternalAutoSyncRequest;
import com.nep.yozora.anime.sync.model.enums.ExternalSource;
import com.nep.yozora.anime.sync.model.vo.AnimeExternalMappingVO;

/**
 * 单番外部数据源映射管理服务
 */
public interface AnimeExternalMappingService {

    AnimeExternalMappingVO getMapping(Long animeId, ExternalSource source);

    AnimeExternalMappingVO saveMapping(Long animeId, SaveExternalMappingRequest request);

    AnimeExternalMappingVO updateAutoSync(Long animeId, UpdateExternalAutoSyncRequest request);

    void deleteMapping(Long animeId, ExternalSource source);
}
