package com.nep.yozora.anime.sync.service;

import java.util.List;

import com.nep.yozora.anime.sync.model.dto.ExternalSearchQuery;
import com.nep.yozora.anime.sync.model.dto.SaveExternalMappingRequest;
import com.nep.yozora.anime.sync.model.enums.ExternalSource;
import com.nep.yozora.anime.sync.model.vo.AnimeExternalMappingVO;
import com.nep.yozora.anime.sync.model.vo.ExternalAnimeCandidateVO;
import com.nep.yozora.anime.sync.model.vo.ExternalAnimePreviewVO;
import com.nep.yozora.anime.sync.model.vo.ExternalCalendarDayVO;
import com.nep.yozora.common.core.response.PageResult;

/**
 * 外部数据源浏览预览与单番外源映射管理服务
 */
public interface AnimeExternalQueryService {

    PageResult<ExternalAnimeCandidateVO> searchExternal(ExternalSearchQuery query);

    List<ExternalCalendarDayVO> getExternalCalendar(ExternalSource source);

    ExternalAnimePreviewVO previewExternal(ExternalSource source, String externalId);

    AnimeExternalMappingVO getMapping(Long animeId, ExternalSource source);

    AnimeExternalMappingVO saveMapping(Long animeId, SaveExternalMappingRequest request);

    void deleteMapping(Long animeId, ExternalSource source);
}
