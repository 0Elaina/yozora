package com.nep.yozora.anime.sync.provider;

import java.util.List;

import com.nep.yozora.anime.sync.model.enums.ExternalSource;
import com.nep.yozora.anime.sync.provider.model.ExternalAnimeDetail;
import com.nep.yozora.anime.sync.provider.model.ExternalCalendarDay;
import com.nep.yozora.anime.sync.provider.model.ExternalEpisodeDetail;
import com.nep.yozora.anime.sync.provider.model.ExternalSearchResult;

/**
 * 可插拔外部番剧数据源适配器接口
 */
public interface AnimeSourceProvider {

    ExternalSource source();

    ExternalSearchResult search(String keyword, int page, int size);

    List<ExternalCalendarDay> getCalendar();

    ExternalAnimeDetail getSubjectDetail(String externalId);

    List<ExternalEpisodeDetail> getEpisodes(String externalId, int maxEpisodes);
}
