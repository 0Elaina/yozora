package com.nep.yozora.anime.sync.service;

import java.util.List;

import com.nep.yozora.anime.sync.model.dto.ExternalSearchQuery;
import com.nep.yozora.anime.sync.model.enums.ExternalSource;
import com.nep.yozora.anime.sync.model.vo.ExternalAnimeCandidateVO;
import com.nep.yozora.anime.sync.model.vo.ExternalAnimePreviewVO;
import com.nep.yozora.anime.sync.model.vo.ExternalCalendarDayVO;
import com.nep.yozora.common.core.response.PageResult;

/**
 * 外部数据源浏览、放送表与预览查询服务
 */
public interface AnimeExternalQueryService {

    PageResult<ExternalAnimeCandidateVO> searchExternal(ExternalSearchQuery query);

    List<ExternalCalendarDayVO> getExternalCalendar(ExternalSource source);

    ExternalAnimePreviewVO previewExternal(ExternalSource source, String externalId);
}
