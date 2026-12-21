package com.nep.yozora.search.anime.service;

import java.util.List;

import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.search.anime.model.dto.AnimeSearchQuery;
import com.nep.yozora.search.anime.model.dto.AnimeSuggestQuery;
import com.nep.yozora.search.anime.model.vo.AnimeSearchItemVO;
import com.nep.yozora.search.anime.model.vo.AnimeSuggestionVO;

public interface AnimeSearchService {

    /**
     * C 端番剧全文检索、多维筛选与排序分页查询
     *
     * @param query 搜索与筛选参数
     * @return 番剧搜索卡片分页结果
     */
    PageResult<AnimeSearchItemVO> searchAnimes(AnimeSearchQuery query);

    /**
     * C 端搜索框番剧标题/原名/别名联想查询
     *
     * @param query 联想查询参数
     * @return 轻量番剧联想卡片列表
     */
    List<AnimeSuggestionVO> suggestAnimes(AnimeSuggestQuery query);
}
