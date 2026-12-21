package com.nep.yozora.search.anime.service;

import java.util.Collection;
import java.util.List;

import com.nep.yozora.anime.api.model.dto.AnimeIndexDocumentDTO;
import com.nep.yozora.search.anime.model.vo.ManualSyncResultVO;

public interface AnimeIndexSyncService {

    /**
     * 批量同步指定番剧到当前对外别名索引（已上架执行 Upsert，未上架或已删除执行 Delete）
     *
     * @param animeIds 番剧 ID 集合
     * @return 本次同步统计结果
     */
    ManualSyncResultVO syncAnimes(Collection<Long> animeIds);

    /**
     * 补刷全量重建窗口期内抵达的并发变更（不再次写入窗口期缓冲集合）
     *
     * @param animeIds 窗口期累积的番剧 ID 集合
     * @return 本次补刷统计结果
     */
    ManualSyncResultVO replayWindowAnimes(Collection<Long> animeIds);

    /**
     * 批量局部更新指定番剧在当前别名索引中的互动统计与热度分（文档不存在时静默忽略）
     *
     * @param animeIds 番剧 ID 集合
     */
    void syncStats(Collection<Long> animeIds);

    /**
     * 向指定物理索引批量写入一批已上架番剧文档（供零停机全量重建复用）
     *
     * @param targetIndex 目标物理索引名称
     * @param animeDocs   已上架番剧权威元数据批次
     * @return 本批成功写入文档数
     */
    int bulkIndexBatch(String targetIndex, List<AnimeIndexDocumentDTO> animeDocs);
}
