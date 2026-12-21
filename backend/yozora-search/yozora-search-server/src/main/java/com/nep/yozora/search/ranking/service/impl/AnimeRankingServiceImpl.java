package com.nep.yozora.search.ranking.service.impl;

import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.web.file.FileUrlResolver;
import com.nep.yozora.search.api.constants.SearchApiCode;
import com.nep.yozora.search.common.model.doc.AnimeEsDocument;
import com.nep.yozora.search.common.support.ElasticsearchErrorSupport;
import com.nep.yozora.search.config.properties.SearchRankingProperties;
import com.nep.yozora.search.ranking.model.dto.AnimeRankingCacheSnapshot;
import com.nep.yozora.search.ranking.model.dto.AnimeRankingQuery;
import com.nep.yozora.search.ranking.model.enums.AnimeRankingType;
import com.nep.yozora.search.ranking.model.vo.AnimeRankingItemVO;
import com.nep.yozora.search.ranking.model.vo.AnimeRankingVO;
import com.nep.yozora.search.ranking.model.vo.RankingCacheEvictVO;
import com.nep.yozora.search.ranking.service.AnimeRankingService;
import com.nep.yozora.search.ranking.support.AnimeRankingCacheManager;
import com.nep.yozora.search.ranking.support.AnimeRankingDslBuilder;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import co.elastic.clients.elasticsearch.core.SearchRequest;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.search.Hit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class AnimeRankingServiceImpl implements AnimeRankingService {

    private final ElasticsearchClient elasticsearchClient;
    private final AnimeRankingDslBuilder dslBuilder;
    private final AnimeRankingCacheManager cacheManager;
    private final SearchRankingProperties rankingProperties;
    private final FileUrlResolver fileUrlResolver;

    @Override
    public AnimeRankingVO getAnimeRanking(AnimeRankingQuery query) {
        AnimeRankingType type = query.resolvedType();
        Long categoryId = query.getCategoryId();
        int maxLimit = rankingProperties.resolvedMaxLimit();
        int limit = query.getLimit() != null ? query.getLimit() : rankingProperties.resolvedDefaultLimit();
        if (limit > maxLimit) {
            throw new BusinessException(ApiCode.BAD_REQUEST, "榜单条数不能超过 " + maxLimit);
        }

        // 先读取当前版本号与缓存快照，命中则直接切片并动态解析封面 URL
        long version = cacheManager.currentVersion();
        Optional<AnimeRankingCacheSnapshot> cached = cacheManager.getSnapshot(version, type, categoryId);
        if (cached.isPresent()) {
            return toRankingVO(type, categoryId, cached.get(), limit);
        }

        // 缓存未命中时回源查询 ES Top N 快照并按需回填缓存
        SearchRequest request = dslBuilder.buildRankingRequest(type, categoryId);
        List<AnimeEsDocument> docs;
        try {
            SearchResponse<AnimeEsDocument> response = elasticsearchClient.search(request, AnimeEsDocument.class);
            docs = response.hits().hits().stream()
                    .map(Hit::source)
                    .filter(doc -> doc != null)
                    .toList();
        } catch (ElasticsearchException ex) {
            if (ElasticsearchErrorSupport.isIndexNotFound(ex)) {
                log.warn("番剧搜索索引尚未初始化，返回空排行榜结果: type={}, categoryId={}", type, categoryId);
                return new AnimeRankingVO(
                        type,
                        categoryId != null ? String.valueOf(categoryId) : null,
                        TimeUtils.utcNow(),
                        List.of());
            }
            throw new BusinessException(SearchApiCode.SEARCH_ENGINE_UNAVAILABLE, "查询番剧排行榜失败", ex);
        } catch (IOException ex) {
            throw new BusinessException(SearchApiCode.SEARCH_ENGINE_UNAVAILABLE, "查询番剧排行榜失败", ex);
        }

        AnimeRankingCacheSnapshot snapshot = new AnimeRankingCacheSnapshot(TimeUtils.utcNow(), docs);
        cacheManager.putSnapshot(version, type, categoryId, snapshot);
        return toRankingVO(type, categoryId, snapshot, limit);
    }

    @Override
    public RankingCacheEvictVO evictRankingCache() {
        long newVersion = cacheManager.evictAll();
        OffsetDateTime evictedAt = TimeUtils.utcNow();
        log.info("管理端手动刷新番剧排行榜缓存完成: operatorId={}, cacheVersion={}",
                AuthContext.currentAccountId(), newVersion);
        return new RankingCacheEvictVO(newVersion, evictedAt);
    }

    private AnimeRankingVO toRankingVO(
            AnimeRankingType type,
            Long categoryId,
            AnimeRankingCacheSnapshot snapshot,
            int limit) {
        List<AnimeEsDocument> source = snapshot.items() != null ? snapshot.items() : List.of();
        int count = Math.min(limit, source.size());
        List<AnimeRankingItemVO> items = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            AnimeEsDocument doc = source.get(i);
            String coverUrl = fileUrlResolver.resolvePublicUrl(doc.coverObjectKey());
            items.add(AnimeRankingItemVO.of(i + 1, doc, coverUrl));
        }
        return new AnimeRankingVO(
                type,
                categoryId != null ? String.valueOf(categoryId) : null,
                snapshot.updatedAt(),
                items);
    }
}
