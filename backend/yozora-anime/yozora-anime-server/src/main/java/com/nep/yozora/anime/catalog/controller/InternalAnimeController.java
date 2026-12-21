package com.nep.yozora.anime.catalog.controller;

import java.util.List;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.anime.api.model.dto.AnimeBatchQueryRequest;
import com.nep.yozora.anime.api.model.dto.AnimeIndexDocumentDTO;
import com.nep.yozora.anime.api.model.dto.AnimeIndexScanRequest;
import com.nep.yozora.anime.api.model.dto.AnimeInternalSummaryDTO;
import com.nep.yozora.anime.catalog.service.AnimeInternalQueryService;
import com.nep.yozora.common.core.response.ApiResponse;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

@Hidden
@Validated
@RestController
@RequestMapping("/internal/v1/animes")
@RequiredArgsConstructor
public class InternalAnimeController {
    private final AnimeInternalQueryService animeInternalQueryService;

    /**
     * 查询单个番剧内部摘要信息
     *
     * @param animeId 番剧ID
     * @return 番剧内部摘要DTO响应
     */
    @GetMapping("/{animeId}")
    public ApiResponse<AnimeInternalSummaryDTO> getAnime(
            @PathVariable @Positive(message = "番剧 ID 必须大于 0") Long animeId) {
        return ApiResponse.success(
                animeInternalQueryService.getInternalAnime(animeId));
    }

    /**
     * 批量查询番剧内部摘要信息
     *
     * @param request 番剧批量查询请求
     * @return 番剧内部摘要DTO列表响应
     */
    @PostMapping("/batch-query")
    public ApiResponse<List<AnimeInternalSummaryDTO>> batchGetAnimes(
            @Valid @RequestBody AnimeBatchQueryRequest request) {
        return ApiResponse.success(
                animeInternalQueryService.batchGetInternalAnimes(request.animeIds()));
    }

    /**
     * 批量查询已上架番剧搜索索引文档快照
     *
     * @param request 番剧批量查询请求
     * @return 已上架番剧索引文档快照列表响应
     */
    @PostMapping("/search-docs/batch-query")
    public ApiResponse<List<AnimeIndexDocumentDTO>> batchGetSearchDocuments(
            @Valid @RequestBody AnimeBatchQueryRequest request) {
        return ApiResponse.success(
                animeInternalQueryService.batchGetSearchDocuments(request.animeIds()));
    }

    /**
     * 按主键升序游标扫描已上架番剧搜索索引文档快照
     *
     * @param request 游标扫描请求
     * @return 按主键升序排列的已上架番剧索引文档快照列表响应
     */
    @PostMapping("/search-docs/scan")
    public ApiResponse<List<AnimeIndexDocumentDTO>> scanPublishedSearchDocuments(
            @Valid @RequestBody AnimeIndexScanRequest request) {
        return ApiResponse.success(
                animeInternalQueryService.scanPublishedSearchDocuments(request));
    }
}