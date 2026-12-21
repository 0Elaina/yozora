package com.nep.yozora.search.anime.support;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.redis.helper.RedisHelper;
import com.nep.yozora.search.api.constants.SearchApiCode;
import com.nep.yozora.search.common.constants.SearchRedisConstants;
import com.nep.yozora.search.common.support.ElasticsearchErrorSupport;
import com.nep.yozora.search.config.properties.SearchIndexProperties;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.indices.UpdateAliasesRequest;
import co.elastic.clients.elasticsearch.indices.UpdateAliasesResponse;
import co.elastic.clients.elasticsearch.indices.update_aliases.Action;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 番剧 ES 索引生命周期管理器（封装建索引、互斥初始化别名、切别名状态核验与安全索引回收）
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AnimeIndexManager {

    private static final String MAPPING_RESOURCE_PATH = "elasticsearch/anime-index-mapping.json";
    private static final DateTimeFormatter INDEX_SUFFIX_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");
    private static final Duration ALIAS_INIT_LOCK_TTL = Duration.ofSeconds(30);

    private final ElasticsearchClient elasticsearchClient;
    private final SearchIndexProperties indexProperties;
    private final RedisHelper redisHelper;
    private final AnimeIndexWriteCoordinator writeCoordinator;

    private volatile String cachedMappingJson;

    /**
     * 互斥确保对外统一别名已初始化且仅指向单一物理索引
     */
    public void ensureAliasReady() {
        writeCoordinator.run(this::ensureAliasReadyInternal);
    }

    /**
     * 创建新的带时间戳物理索引并加载映射模板
     *
     * @return 新建物理索引名称
     */
    public String createPhysicalIndex() {
        String suffix = TimeUtils.utcNow().atZoneSameInstant(ZoneOffset.UTC).format(INDEX_SUFFIX_FORMATTER);
        String physicalIndex = indexProperties.animeAlias() + "_" + suffix;
        String mappingJson = loadMappingJson();
        ElasticsearchErrorSupport.executeVoid(
                () -> elasticsearchClient.indices().create(req -> req
                        .index(physicalIndex)
                        .withJson(new StringReader(mappingJson))),
                "创建番剧搜索物理索引失败");
        log.info("已创建新的番剧 ES 物理索引: index={}", physicalIndex);
        return physicalIndex;
    }

    /**
     * 原子将别名切换至新物理索引，核验响应与最终绑定状态后再返回待回收的旧物理索引列表
     *
     * @param newPhysicalIndex 已完成全量灌数与窗口期补刷的新物理索引名
     * @return 确认已解绑的旧物理索引名列表
     */
    public List<String> switchAlias(String newPhysicalIndex) {
        String alias = indexProperties.animeAlias();
        return ElasticsearchErrorSupport.execute(() -> {
            List<String> oldIndices = listAliasedIndices(alias);
            List<Action> actions = new ArrayList<>();
            List<String> toRemove = new ArrayList<>();
            for (String oldIndex : oldIndices) {
                if (!oldIndex.equals(newPhysicalIndex)) {
                    actions.add(Action.of(a -> a.remove(r -> r.index(oldIndex).alias(alias))));
                    toRemove.add(oldIndex);
                }
            }
            actions.add(Action.of(a -> a.add(add -> add
                    .index(newPhysicalIndex)
                    .alias(alias)
                    .isWriteIndex(true))));

            UpdateAliasesResponse response = elasticsearchClient.indices()
                    .updateAliases(UpdateAliasesRequest.of(req -> req.actions(actions)));
            if (!response.acknowledged()) {
                throw new BusinessException(
                        SearchApiCode.SEARCH_ENGINE_UNAVAILABLE,
                        "切换番剧搜索索引别名未被集群确认: alias=" + alias);
            }

            List<String> finalIndices = listAliasedIndices(alias);
            if (finalIndices.size() != 1 || !newPhysicalIndex.equals(finalIndices.getFirst())) {
                throw new BusinessException(
                        SearchApiCode.SEARCH_ENGINE_UNAVAILABLE,
                        "切换番剧搜索索引别名后绑定状态异常: expected=" + newPhysicalIndex + ", actual=" + finalIndices);
            }

            log.info("已原子切换并核验番剧 ES 别名: alias={}, newIndex={}, oldIndices={}",
                    alias, newPhysicalIndex, toRemove);
            return toRemove;
        }, "切换番剧搜索索引别名失败");
    }

    /**
     * 安全回收已确认解绑的旧物理索引（删除前逐一二次确认不在当前别名下）
     *
     * @param oldIndices 旧物理索引列表
     */
    public void cleanupOldIndices(List<String> oldIndices) {
        if (oldIndices == null || oldIndices.isEmpty()) {
            return;
        }
        for (String oldIndex : oldIndices) {
            deleteUnaliasedIndexQuietly(oldIndex);
        }
    }

    /**
     * 刷新指定物理索引使新写入文档立即可检索
     *
     * @param indexName 物理索引或别名
     */
    public void refreshIndex(String indexName) {
        ElasticsearchErrorSupport.executeVoid(
                () -> elasticsearchClient.indices().refresh(req -> req.index(indexName)),
                "刷新番剧搜索索引失败");
    }

    /**
     * 仅在明确确认当前对外别名未指向目标索引时才静默删除；
     * 若别名已指向目标索引或无法确认别名状态，则保留现场避免误删在线服务索引
     *
     * @param indexName 待清理的物理索引名
     */
    public void deleteUnaliasedIndexQuietly(String indexName) {
        if (indexName == null || indexName.isBlank()) {
            return;
        }
        String alias = indexProperties.animeAlias();
        List<String> aliasedIndices;
        try {
            aliasedIndices = listAliasedIndices(alias);
        } catch (Exception ex) {
            log.warn("无法确认番剧 ES 别名当前绑定状态，已保留索引现场避免误删: alias={}, index={}",
                    alias, indexName, ex);
            return;
        }

        if (aliasedIndices.contains(indexName)) {
            log.warn("检测到番剧 ES 别名正指向目标索引，已跳过删除以保护在线服务: alias={}, index={}",
                    alias, indexName);
            return;
        }

        try {
            elasticsearchClient.indices().delete(req -> req.index(indexName));
            log.info("已安全删除未绑定别名的番剧 ES 物理索引: index={}", indexName);
        } catch (Exception ex) {
            log.warn("删除未绑定别名的番剧 ES 物理索引失败（可稍后手工清理）: index={}", indexName, ex);
        }
    }

    /**
     * 查询当前别名关联的物理索引列表与文档总数
     *
     * @return 索引实时快照
     */
    public AnimeIndexSnapshot getIndexSnapshot() {
        String alias = indexProperties.animeAlias();
        return ElasticsearchErrorSupport.execute(() -> {
            List<String> activeIndices = listAliasedIndices(alias);
            if (activeIndices.isEmpty()) {
                return new AnimeIndexSnapshot(alias, List.of(), 0L);
            }
            long count = elasticsearchClient.count(req -> req.index(alias)).count();
            return new AnimeIndexSnapshot(alias, activeIndices, count);
        }, "查询番剧搜索索引状态失败");
    }

    private void ensureAliasReadyInternal() {
        String alias = indexProperties.animeAlias();
        List<String> existingIndices = ElasticsearchErrorSupport.execute(
                () -> listAliasedIndices(alias), "检查番剧搜索索引别名失败");
        if (existingIndices.size() == 1) {
            return;
        }
        if (existingIndices.size() > 1) {
            throw new BusinessException(
                    SearchApiCode.SEARCH_ENGINE_UNAVAILABLE,
                    "番剧搜索索引别名绑定了多个物理索引，请执行全量重建修复: " + existingIndices);
        }

        // 通过 Redis 互斥锁保证跨并发/跨实例不会重复创建物理索引并绑定到同一别名
        String lockToken = UUID.randomUUID().toString();
        boolean acquired = redisHelper.setIfAbsent(
                SearchRedisConstants.ANIME_ALIAS_INIT_LOCK_KEY, lockToken, ALIAS_INIT_LOCK_TTL);
        if (!acquired) {
            throw new BusinessException(SearchApiCode.SEARCH_ENGINE_UNAVAILABLE, "番剧搜索索引正在初始化中，请稍后重试");
        }

        String createdIndex = null;
        try {
            List<String> rechecked = ElasticsearchErrorSupport.execute(
                    () -> listAliasedIndices(alias), "二次检查番剧搜索索引别名失败");
            if (!rechecked.isEmpty()) {
                if (rechecked.size() > 1) {
                    throw new BusinessException(
                            SearchApiCode.SEARCH_ENGINE_UNAVAILABLE,
                            "番剧搜索索引别名绑定了多个物理索引，请执行全量重建修复: " + rechecked);
                }
                return;
            }

            boolean rawIndexExists = ElasticsearchErrorSupport.execute(
                    () -> elasticsearchClient.indices().exists(req -> req.index(alias)).value(),
                    "检查同名物理索引失败");
            if (rawIndexExists) {
                throw new BusinessException(
                        SearchApiCode.SEARCH_ENGINE_UNAVAILABLE,
                        "检测到与目标别名同名的物理索引占位，无法自动绑定别名: " + alias);
            }

            createdIndex = createPhysicalIndex();
            final String targetIndex = createdIndex;
            UpdateAliasesResponse response = ElasticsearchErrorSupport.execute(
                    () -> elasticsearchClient.indices().updateAliases(req -> req
                            .actions(action -> action.add(add -> add
                                    .index(targetIndex)
                                    .alias(alias)
                                    .isWriteIndex(true)))),
                    "绑定番剧搜索初始索引别名失败");
            if (!response.acknowledged()) {
                throw new BusinessException(
                        SearchApiCode.SEARCH_ENGINE_UNAVAILABLE,
                        "绑定番剧搜索初始索引别名未被集群确认: alias=" + alias);
            }

            List<String> boundIndices = ElasticsearchErrorSupport.execute(
                    () -> listAliasedIndices(alias), "核验番剧搜索初始索引别名绑定失败");
            if (boundIndices.size() != 1 || !targetIndex.equals(boundIndices.getFirst())) {
                throw new BusinessException(
                        SearchApiCode.SEARCH_ENGINE_UNAVAILABLE,
                        "绑定番剧搜索初始索引别名后状态异常: expected=" + targetIndex + ", actual=" + boundIndices);
            }
            log.info("已自动初始化番剧 ES 物理索引并绑定别名: alias={}, index={}", alias, createdIndex);
        } catch (RuntimeException ex) {
            if (createdIndex != null) {
                deleteUnaliasedIndexQuietly(createdIndex);
            }
            throw ex;
        } finally {
            redisHelper.deleteIfEquals(SearchRedisConstants.ANIME_ALIAS_INIT_LOCK_KEY, lockToken);
        }
    }

    private List<String> listAliasedIndices(String alias) throws IOException {
        boolean exists = elasticsearchClient.indices().existsAlias(req -> req.name(alias)).value();
        if (!exists) {
            return List.of();
        }
        Set<String> indices = elasticsearchClient.indices().getAlias(req -> req.name(alias)).aliases().keySet();
        return indices.stream().sorted().toList();
    }

    private String loadMappingJson() {
        if (cachedMappingJson != null) {
            return cachedMappingJson;
        }
        try {
            ClassPathResource resource = new ClassPathResource(MAPPING_RESOURCE_PATH);
            String json = resource.getContentAsString(StandardCharsets.UTF_8);
            cachedMappingJson = json;
            return json;
        } catch (IOException ex) {
            throw new IllegalStateException("读取番剧 ES 索引映射模板失败: " + MAPPING_RESOURCE_PATH, ex);
        }
    }
}
