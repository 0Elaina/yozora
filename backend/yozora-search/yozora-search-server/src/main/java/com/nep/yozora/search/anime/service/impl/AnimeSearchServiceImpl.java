package com.nep.yozora.search.anime.service.impl;

import java.io.IOException;
import java.util.List;

import org.springframework.stereotype.Service;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.common.web.file.FileUrlResolver;
import com.nep.yozora.search.common.model.doc.AnimeEsDocument;
import com.nep.yozora.search.common.model.doc.AnimeSuggestionEsDoc;
import com.nep.yozora.search.anime.model.dto.AnimeSearchQuery;
import com.nep.yozora.search.anime.model.dto.AnimeSuggestQuery;
import com.nep.yozora.search.anime.model.vo.AnimeSearchHighlightVO;
import com.nep.yozora.search.anime.model.vo.AnimeSearchItemVO;
import com.nep.yozora.search.anime.model.vo.AnimeSuggestionVO;
import com.nep.yozora.search.anime.service.AnimeSearchService;
import com.nep.yozora.search.anime.support.AnimeSearchDslBuilder;
import com.nep.yozora.search.api.constants.SearchApiCode;
import com.nep.yozora.search.common.support.ElasticsearchErrorSupport;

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
public class AnimeSearchServiceImpl implements AnimeSearchService {

    private static final long MAX_RESULT_WINDOW = 10_000L;

    private final ElasticsearchClient elasticsearchClient;
    private final AnimeSearchDslBuilder dslBuilder;
    private final FileUrlResolver fileUrlResolver;

    @Override
    public PageResult<AnimeSearchItemVO> searchAnimes(AnimeSearchQuery query) {
        long page = query.resolvedPage();
        long size = query.resolvedSize();
        if (page > MAX_RESULT_WINDOW || (page - 1L) * size + size > MAX_RESULT_WINDOW) {
            throw new BusinessException(ApiCode.BAD_REQUEST, "搜索结果最多翻阅前 10000 条，请缩小筛选条件");
        }
        long from = (page - 1L) * size;

        SearchRequest request = dslBuilder.buildSearchRequest(query, (int) from, (int) size);
        try {
            SearchResponse<AnimeEsDocument> response = elasticsearchClient.search(request, AnimeEsDocument.class);
            long total = response.hits().total() != null ? response.hits().total().value() : 0L;
            List<AnimeSearchItemVO> items = response.hits().hits().stream()
                    .filter(hit -> hit.source() != null)
                    .map(this::toSearchItem)
                    .toList();
            return new PageResult<>(items, total, page, size);
        } catch (ElasticsearchException ex) {
            if (ElasticsearchErrorSupport.isIndexNotFound(ex)) {
                log.warn("番剧搜索索引尚未初始化，返回空分页结果");
                return new PageResult<>(List.of(), 0L, page, size);
            }
            throw new BusinessException(SearchApiCode.SEARCH_ENGINE_UNAVAILABLE, "执行番剧搜索失败", ex);
        } catch (IOException ex) {
            throw new BusinessException(SearchApiCode.SEARCH_ENGINE_UNAVAILABLE, "执行番剧搜索失败", ex);
        }
    }

    @Override
    public List<AnimeSuggestionVO> suggestAnimes(AnimeSuggestQuery query) {
        SearchRequest request = dslBuilder.buildSuggestRequest(query);
        try {
            SearchResponse<AnimeSuggestionEsDoc> response = elasticsearchClient.search(
                    request, AnimeSuggestionEsDoc.class);
            return response.hits().hits().stream()
                    .map(Hit::source)
                    .filter(doc -> doc != null)
                    .map(doc -> AnimeSuggestionVO.of(doc, fileUrlResolver.resolvePublicUrl(doc.coverObjectKey())))
                    .toList();
        } catch (ElasticsearchException ex) {
            if (ElasticsearchErrorSupport.isIndexNotFound(ex)) {
                log.warn("番剧搜索索引尚未初始化，返回空联想列表");
                return List.of();
            }
            throw new BusinessException(SearchApiCode.SEARCH_ENGINE_UNAVAILABLE, "执行番剧联想查询失败", ex);
        } catch (IOException ex) {
            throw new BusinessException(SearchApiCode.SEARCH_ENGINE_UNAVAILABLE, "执行番剧联想查询失败", ex);
        }
    }

    private AnimeSearchItemVO toSearchItem(Hit<AnimeEsDocument> hit) {
        AnimeEsDocument doc = hit.source();
        String coverUrl = fileUrlResolver.resolvePublicUrl(doc.coverObjectKey());
        AnimeSearchHighlightVO highlights = AnimeSearchHighlightVO.fromEsHighlight(hit.highlight());
        return AnimeSearchItemVO.of(doc, coverUrl, highlights);
    }
}
