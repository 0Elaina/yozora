package com.nep.yozora.anime.sync.provider;

import java.util.List;

import com.nep.yozora.anime.api.model.enums.BroadcastStatus;
import com.nep.yozora.anime.sync.model.enums.ExternalSource;
import com.nep.yozora.anime.sync.provider.model.ExternalAnimeDetail;
import com.nep.yozora.anime.sync.provider.model.ExternalCalendarDay;
import com.nep.yozora.anime.sync.provider.model.ExternalEpisodePage;
import com.nep.yozora.anime.sync.provider.model.ExternalSearchResult;

/**
 * 可插拔外部番剧数据源适配器接口
 */
public interface AnimeSourceProvider {

    ExternalSource source();

    /**
     * 规范化外部条目 ID（如去除前导零），保障唯一绑定约束与远端查询口径一致
     */
    String normalizeExternalId(String rawExternalId);

    ExternalSearchResult search(String keyword, int page, int size);

    List<ExternalCalendarDay> getCalendar();

    ExternalAnimeDetail getSubjectDetail(String externalId);

    ExternalEpisodePage getEpisodes(String externalId, int startOffset, int maxEpisodes);

    /**
     * 结合条目详情、分集窗口完整性与本地既有状态推导连载状态；信息不足时保留既有状态避免误判完结
     */
    BroadcastStatus resolveBroadcastStatus(
            ExternalAnimeDetail detail,
            ExternalEpisodePage episodePage,
            BroadcastStatus existingStatus);
}
