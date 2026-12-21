package com.nep.yozora.search.anime.controller;

import java.util.List;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.search.anime.model.dto.AnimeSearchQuery;
import com.nep.yozora.search.anime.model.dto.AnimeSuggestQuery;
import com.nep.yozora.search.anime.model.vo.AnimeSearchItemVO;
import com.nep.yozora.search.anime.model.vo.AnimeSuggestionVO;
import com.nep.yozora.search.anime.service.AnimeSearchService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@Validated
@RestController
@RequestMapping("/api/v1/search/animes")
@RequiredArgsConstructor
@Tag(name = "番剧搜索", description = "C 端番剧全文检索、多维筛选排序与标题联想接口")
public class AnimeSearchController {

    private final AnimeSearchService animeSearchService;

    @Operation(summary = "全文检索与多维筛选番剧")
    @GetMapping
    public ApiResponse<PageResult<AnimeSearchItemVO>> searchAnimes(
            @ParameterObject @Valid AnimeSearchQuery query) {
        return ApiResponse.success(animeSearchService.searchAnimes(query));
    }

    @Operation(summary = "搜索框番剧标题与别名联想")
    @GetMapping("/suggestions")
    public ApiResponse<List<AnimeSuggestionVO>> suggestAnimes(
            @ParameterObject @Valid AnimeSuggestQuery query) {
        return ApiResponse.success(animeSearchService.suggestAnimes(query));
    }
}
