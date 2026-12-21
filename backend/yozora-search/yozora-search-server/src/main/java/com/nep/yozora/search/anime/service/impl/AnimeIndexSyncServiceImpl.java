package com.nep.yozora.search.anime.service.impl;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.nep.yozora.anime.api.client.AnimeInternalClient;
import com.nep.yozora.anime.api.model.dto.AnimeBatchQueryRequest;
import com.nep.yozora.anime.api.model.dto.AnimeIndexDocumentDTO;
import com.nep.yozora.common.core.utils.ResponseUtils;
import com.nep.yozora.interaction.api.client.InteractionInternalClient;
import com.nep.yozora.interaction.api.model.dto.AnimeStatsBatchQueryRequest;
import com.nep.yozora.interaction.api.model.dto.AnimeStatsInternalDTO;
import com.nep.yozora.search.anime.model.doc.AnimeEsStatsPatch;
import com.nep.yozora.search.common.model.doc.AnimeEsDocument;
import com.nep.yozora.search.anime.model.vo.ManualSyncResultVO;
import com.nep.yozora.search.anime.service.AnimeIndexSyncService;
import com.nep.yozora.search.anime.support.AnimeDocumentAssembler;
import com.nep.yozora.search.anime.support.AnimeIndexManager;
import com.nep.yozora.search.anime.support.AnimeIndexWriteCoordinator;
import com.nep.yozora.search.anime.support.ReindexWindowBuffer;
import com.nep.yozora.search.common.support.ElasticsearchErrorSupport;
import com.nep.yozora.search.config.properties.SearchIndexProperties;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.BulkRequest;
import co.elastic.clients.elasticsearch.core.BulkResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class AnimeIndexSyncServiceImpl implements AnimeIndexSyncService {

    private static final int INTERNAL_BATCH_LIMIT = 100;

    private final ElasticsearchClient elasticsearchClient;
    private final AnimeInternalClient animeInternalClient;
    private final InteractionInternalClient interactionInternalClient;
    private final AnimeDocumentAssembler documentAssembler;
    private final AnimeIndexManager indexManager;
    private final ReindexWindowBuffer windowBuffer;
    private final AnimeIndexWriteCoordinator writeCoordinator;
    private final SearchIndexProperties indexProperties;

    @Override
    public ManualSyncResultVO syncAnimes(Collection<Long> animeIds) {
        List<Long> distinctIds = normalizeIds(animeIds);
        if (distinctIds.isEmpty()) {
            return new ManualSyncResultVO(0, 0, 0);
        }

        // 同步 HTTP 入口使用有界等锁，防止长阻塞耗尽请求线程
        return writeCoordinator.execute(() -> syncAnimesUnderLock(distinctIds));
    }

    @Override
    public void syncAnimesFromEvent(Collection<Long> animeIds) {
        List<Long> distinctIds = normalizeIds(animeIds);
        if (distinctIds.isEmpty()) {
            return;
        }

        // MQ 消费入口使用可中断阻塞等锁，避免正常锁竞争导致增量事件误入死信队列
        writeCoordinator.executeInterruptibly(() -> syncAnimesUnderLock(distinctIds));
    }

    private ManualSyncResultVO syncAnimesUnderLock(List<Long> distinctIds) {
        indexManager.ensureAliasReady();
        windowBuffer.recordIfReindexing(distinctIds);
        return executeSyncToTargetIndex(indexProperties.animeAlias(), distinctIds);
    }

    @Override
    public void syncStats(Collection<Long> animeIds) {
        List<Long> distinctIds = normalizeIds(animeIds);
        if (distinctIds.isEmpty()) {
            return;
        }

        writeCoordinator.runInterruptibly(() -> {
            indexManager.ensureAliasReady();
            windowBuffer.recordIfReindexing(distinctIds);

            String alias = indexProperties.animeAlias();
            for (int start = 0; start < distinctIds.size(); start += INTERNAL_BATCH_LIMIT) {
                List<Long> batchIds = distinctIds.subList(
                        start, Math.min(start + INTERNAL_BATCH_LIMIT, distinctIds.size()));
                Map<Long, AnimeStatsInternalDTO> statsMap = fetchAnimeStatsMap(batchIds);

                BulkRequest.Builder bulk = new BulkRequest.Builder();
                for (Long animeId : batchIds) {
                    AnimeEsStatsPatch patch = documentAssembler.buildStatsPatch(statsMap.get(animeId));
                    bulk.operations(op -> op.update(upd -> upd
                            .index(alias)
                            .id(String.valueOf(animeId))
                            .action(a -> a.doc(patch))));
                }
                // 仅忽略目标文档缺失（document_missing_exception），索引不存在等异常仍严格上抛
                executeBulk(bulk.build(), true);
            }
            log.debug("番剧 ES 互动统计局部同步完成: count={}", distinctIds.size());
        });
    }

    @Override
    public ManualSyncResultVO syncAnimesToIndex(String targetIndex, Collection<Long> animeIds) {
        List<Long> distinctIds = normalizeIds(animeIds);
        if (distinctIds.isEmpty()) {
            return new ManualSyncResultVO(0, 0, 0);
        }
        return executeSyncToTargetIndex(targetIndex, distinctIds);
    }

    @Override
    public int bulkIndexBatch(String targetIndex, List<AnimeIndexDocumentDTO> animeDocs) {
        if (animeDocs == null || animeDocs.isEmpty()) {
            return 0;
        }
        List<Long> ids = animeDocs.stream().map(AnimeIndexDocumentDTO::id).toList();
        Map<Long, AnimeStatsInternalDTO> statsMap = fetchAnimeStatsMap(ids);

        BulkRequest.Builder bulk = new BulkRequest.Builder();
        for (AnimeIndexDocumentDTO animeDoc : animeDocs) {
            AnimeEsDocument esDoc = documentAssembler.assemble(animeDoc, statsMap.get(animeDoc.id()));
            bulk.operations(op -> op.index(idx -> idx
                    .index(targetIndex)
                    .id(String.valueOf(esDoc.id()))
                    .document(esDoc)));
        }

        executeBulk(bulk.build(), false);
        return animeDocs.size();
    }

    private ManualSyncResultVO executeSyncToTargetIndex(String targetIndex, List<Long> distinctIds) {
        int totalUpserted = 0;
        int totalDeleted = 0;

        for (int start = 0; start < distinctIds.size(); start += INTERNAL_BATCH_LIMIT) {
            List<Long> batchIds = distinctIds.subList(
                    start, Math.min(start + INTERNAL_BATCH_LIMIT, distinctIds.size()));
            List<AnimeIndexDocumentDTO> publishedDocs = fetchAnimeDocuments(batchIds);
            Map<Long, AnimeStatsInternalDTO> statsMap = publishedDocs.isEmpty()
                    ? Map.of()
                    : fetchAnimeStatsMap(publishedDocs.stream().map(AnimeIndexDocumentDTO::id).toList());

            Set<Long> publishedIdSet = new HashSet<>();
            BulkRequest.Builder bulk = new BulkRequest.Builder();
            for (AnimeIndexDocumentDTO animeDoc : publishedDocs) {
                publishedIdSet.add(animeDoc.id());
                AnimeEsDocument esDoc = documentAssembler.assemble(animeDoc, statsMap.get(animeDoc.id()));
                bulk.operations(op -> op.index(idx -> idx
                        .index(targetIndex)
                        .id(String.valueOf(esDoc.id()))
                        .document(esDoc)));
            }
            for (Long id : batchIds) {
                if (!publishedIdSet.contains(id)) {
                    bulk.operations(op -> op.delete(del -> del
                            .index(targetIndex)
                            .id(String.valueOf(id))));
                    totalDeleted++;
                }
            }

            executeBulk(bulk.build(), true);
            totalUpserted += publishedDocs.size();
        }

        log.info("番剧 ES 批量同步完成: targetIndex={}, requested={}, upserted={}, deleted={}",
                targetIndex, distinctIds.size(), totalUpserted, totalDeleted);
        return new ManualSyncResultVO(distinctIds.size(), totalUpserted, totalDeleted);
    }

    private List<AnimeIndexDocumentDTO> fetchAnimeDocuments(List<Long> animeIds) {
        return ResponseUtils.getListData(
                animeInternalClient.batchGetSearchDocuments(new AnimeBatchQueryRequest(animeIds)));
    }

    private Map<Long, AnimeStatsInternalDTO> fetchAnimeStatsMap(List<Long> animeIds) {
        if (animeIds == null || animeIds.isEmpty()) {
            return Map.of();
        }
        List<AnimeStatsInternalDTO> statsList = ResponseUtils.getListData(
                interactionInternalClient.batchGetAnimeStats(new AnimeStatsBatchQueryRequest(animeIds)));
        return statsList.stream().collect(Collectors.toMap(
                AnimeStatsInternalDTO::animeId,
                Function.identity(),
                (existing, replacement) -> replacement));
    }

    private void executeBulk(BulkRequest request, boolean ignoreDocMissing) {
        BulkResponse response = ElasticsearchErrorSupport.execute(
                () -> elasticsearchClient.bulk(request),
                "批量写入番剧搜索索引失败");
        ElasticsearchErrorSupport.validateBulkResponse(response, ignoreDocMissing);
    }

    private List<Long> normalizeIds(Collection<Long> animeIds) {
        if (animeIds == null || animeIds.isEmpty()) {
            return List.of();
        }
        return animeIds.stream()
                .filter(Objects::nonNull)
                .filter(id -> id > 0)
                .distinct()
                .toList();
    }
}
