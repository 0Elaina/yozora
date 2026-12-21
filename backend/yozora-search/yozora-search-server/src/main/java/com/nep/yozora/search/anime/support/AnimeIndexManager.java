package com.nep.yozora.search.anime.support;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.search.api.constants.SearchApiCode;
import com.nep.yozora.search.config.properties.SearchIndexProperties;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.indices.UpdateAliasesRequest;
import co.elastic.clients.elasticsearch.indices.update_aliases.Action;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 番剧 ES 索引生命周期管理器（封装建索引、别名初始化、零停机原子切换与旧索引回收）
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AnimeIndexManager {

    private static final String MAPPING_RESOURCE_PATH = "elasticsearch/anime-index-mapping.json";
    private static final DateTimeFormatter INDEX_SUFFIX_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

    private final ElasticsearchClient elasticsearchClient;
    private final SearchIndexProperties indexProperties;

    private volatile String cachedMappingJson;

    /**
     * 确保对外统一别名存在；若尚未初始化则自动创建物理索引并绑定别名
     */
    public void ensureAliasReady() {
        String alias = indexProperties.animeAlias();
        try {
            boolean aliasExists = elasticsearchClient.indices()
                    .existsAlias(req -> req.name(alias))
                    .value();
            if (aliasExists) {
                return;
            }
            // 防御性检查：避免同名物理索引占位导致建别名冲突
            boolean rawIndexExists = elasticsearchClient.indices()
                    .exists(req -> req.index(alias))
                    .value();
            if (rawIndexExists) {
                log.warn("检测到与目标别名同名的物理索引已存在，跳过自动初始化: alias={}", alias);
                return;
            }

            String physicalIndex = createPhysicalIndex();
            elasticsearchClient.indices().updateAliases(req -> req
                    .actions(action -> action.add(add -> add.index(physicalIndex).alias(alias))));
            log.info("已自动初始化番剧 ES 物理索引并绑定别名: alias={}, index={}", alias, physicalIndex);
        } catch (IOException ex) {
            throw new BusinessException(SearchApiCode.SEARCH_ENGINE_UNAVAILABLE, "初始化番剧搜索索引失败", ex);
        }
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
        try {
            elasticsearchClient.indices().create(req -> req
                    .index(physicalIndex)
                    .withJson(new StringReader(mappingJson)));
            log.info("已创建新的番剧 ES 物理索引: index={}", physicalIndex);
            return physicalIndex;
        } catch (IOException ex) {
            throw new BusinessException(SearchApiCode.SEARCH_ENGINE_UNAVAILABLE, "创建番剧搜索物理索引失败", ex);
        }
    }

    /**
     * 将别名原子切换至新物理索引，并在切换完成后静默清理旧物理索引
     *
     * @param newPhysicalIndex 已完成全量灌数的新物理索引名
     * @return 被替换并清理的旧物理索引名列表
     */
    public List<String> switchAliasAndCleanup(String newPhysicalIndex) {
        String alias = indexProperties.animeAlias();
        try {
            List<String> oldIndices = listAliasedIndices(alias);
            List<Action> actions = new ArrayList<>();
            for (String oldIndex : oldIndices) {
                if (!oldIndex.equals(newPhysicalIndex)) {
                    actions.add(Action.of(a -> a.remove(r -> r.index(oldIndex).alias(alias))));
                }
            }
            actions.add(Action.of(a -> a.add(add -> add.index(newPhysicalIndex).alias(alias))));

            elasticsearchClient.indices().updateAliases(UpdateAliasesRequest.of(req -> req.actions(actions)));
            log.info("已原子切换番剧 ES 别名: alias={}, newIndex={}, removedOldIndices={}",
                    alias, newPhysicalIndex, oldIndices);

            List<String> removed = new ArrayList<>();
            for (String oldIndex : oldIndices) {
                if (!oldIndex.equals(newPhysicalIndex)) {
                    deletePhysicalIndexQuietly(oldIndex);
                    removed.add(oldIndex);
                }
            }
            return removed;
        } catch (IOException ex) {
            throw new BusinessException(SearchApiCode.SEARCH_ENGINE_UNAVAILABLE, "切换番剧搜索索引别名失败", ex);
        }
    }

    /**
     * 刷新指定物理索引使新写入文档立即可检索
     *
     * @param indexName 物理索引或别名
     */
    public void refreshIndex(String indexName) {
        try {
            elasticsearchClient.indices().refresh(req -> req.index(indexName));
        } catch (IOException ex) {
            throw new BusinessException(SearchApiCode.SEARCH_ENGINE_UNAVAILABLE, "刷新番剧搜索索引失败", ex);
        }
    }

    /**
     * 静默删除指定物理索引（用于重建失败回滚或旧索引回收）
     *
     * @param indexName 物理索引名
     */
    public void deletePhysicalIndexQuietly(String indexName) {
        if (indexName == null || indexName.isBlank()) {
            return;
        }
        try {
            elasticsearchClient.indices().delete(req -> req.index(indexName));
            log.info("已删除旧番剧 ES 物理索引: index={}", indexName);
        } catch (Exception ex) {
            log.warn("删除番剧 ES 物理索引失败（可稍后手工清理）: index={}", indexName, ex);
        }
    }

    /**
     * 查询当前别名关联的物理索引列表与文档总数
     *
     * @return 索引实时快照
     */
    public AnimeIndexSnapshot getIndexSnapshot() {
        String alias = indexProperties.animeAlias();
        try {
            List<String> activeIndices = listAliasedIndices(alias);
            if (activeIndices.isEmpty()) {
                return new AnimeIndexSnapshot(alias, List.of(), 0L);
            }
            long count = elasticsearchClient.count(req -> req.index(alias)).count();
            return new AnimeIndexSnapshot(alias, activeIndices, count);
        } catch (IOException ex) {
            throw new BusinessException(SearchApiCode.SEARCH_ENGINE_UNAVAILABLE, "查询番剧搜索索引状态失败", ex);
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
