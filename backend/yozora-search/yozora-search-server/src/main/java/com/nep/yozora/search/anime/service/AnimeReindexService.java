package com.nep.yozora.search.anime.service;

import com.nep.yozora.search.anime.model.vo.ReindexTriggerVO;
import com.nep.yozora.search.anime.model.vo.SearchIndexStatusVO;

public interface AnimeReindexService {

    /**
     * 异步触发番剧 ES 零停机全量重建（带分布式互斥锁防并发重入）
     *
     * @return 触发结果与任务 ID
     */
    ReindexTriggerVO triggerReindex();

    /**
     * 查询番剧 ES 当前别名索引状态及最近一次全量重建进度
     *
     * @return 索引与重建状态视图
     */
    SearchIndexStatusVO getIndexStatus();
}
