package com.nep.yozora.search.anime.service;

import java.util.Collection;
import java.util.List;

import com.nep.yozora.anime.api.model.dto.AnimeIndexDocumentDTO;
import com.nep.yozora.search.anime.model.vo.ManualSyncResultVO;

public interface AnimeIndexSyncService {

    /**
     * 串行协调批量同步指定番剧到当前对外别名索引（有界等锁，供管理端同步 HTTP 接口调用）
     *
     * @param animeIds 番剧 ID 集合
     * @return 本次同步统计结果
     */
    ManualSyncResultVO syncAnimes(Collection<Long> animeIds);

    /**
     * 串行协调批量同步指定番剧到当前对外别名索引（可中断阻塞等锁，供 MQ 异步事件消费调用）
     *
     * @param animeIds 番剧 ID 集合
     */
    void syncAnimesFromEvent(Collection<Long> animeIds);

    /**
     * 串行协调批量局部更新指定番剧在当前别名索引中的互动统计与热度分（仅忽略目标文档缺失 404）
     *
     * @param animeIds 番剧 ID 集合
     */
    void syncStats(Collection<Long> animeIds);

    /**
     * 直接向指定物理索引同步一批番剧权威快照（供全量重建切别名前向新物理索引补刷窗口期变更）
     *
     * @param targetIndex 目标物理索引名称
     * @param animeIds    待补刷番剧 ID 集合
     * @return 本次补刷统计结果
     */
    ManualSyncResultVO syncAnimesToIndex(String targetIndex, Collection<Long> animeIds);

    /**
     * 向指定物理索引批量写入一批已上架番剧文档（供零停机全量重建复用）
     *
     * @param targetIndex 目标物理索引名称
     * @param animeDocs   已上架番剧权威元数据批次
     * @return 本批成功写入文档数
     */
    int bulkIndexBatch(String targetIndex, List<AnimeIndexDocumentDTO> animeDocs);
}
