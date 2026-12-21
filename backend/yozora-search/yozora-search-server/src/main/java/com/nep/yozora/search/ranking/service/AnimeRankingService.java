package com.nep.yozora.search.ranking.service;

import com.nep.yozora.search.ranking.model.dto.AnimeRankingQuery;
import com.nep.yozora.search.ranking.model.vo.AnimeRankingVO;
import com.nep.yozora.search.ranking.model.vo.RankingCacheEvictVO;

public interface AnimeRankingService {

    /**
     * 查询指定维度与可选分类的番剧排行榜（优先命中 Redis Top N 快照缓存并按需切片）
     *
     * @param query 榜单查询参数
     * @return 番剧排行榜响应视图
     */
    AnimeRankingVO getAnimeRanking(AnimeRankingQuery query);

    /**
     * 手动刷新全站番剧排行榜缓存（通过原子递增缓存版本号瞬时逻辑失效）
     *
     * @return 最新缓存版本与刷新时间
     */
    RankingCacheEvictVO evictRankingCache();
}
