package com.nep.yozora.search.anime.controller;

import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.search.anime.model.dto.ManualSyncAnimesRequest;
import com.nep.yozora.search.anime.model.vo.ManualSyncResultVO;
import com.nep.yozora.search.anime.model.vo.ReindexTriggerVO;
import com.nep.yozora.search.anime.model.vo.SearchIndexStatusVO;
import com.nep.yozora.search.anime.service.AnimeIndexSyncService;
import com.nep.yozora.search.anime.service.AnimeReindexService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@Validated
@RestController
@RequestMapping("/api/v1/admin/search/animes")
@RequiredArgsConstructor
@Tag(name = "管理端-番剧搜索索引运维", description = "番剧 ES 索引状态查询、零停机异步全量重建与手动批量同步接口")
public class AdminSearchController {

    private final AnimeReindexService animeReindexService;
    private final AnimeIndexSyncService animeIndexSyncService;

    @Operation(summary = "触发番剧索引零停机异步全量重建")
    @PostMapping("/reindex")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ApiResponse<ReindexTriggerVO> triggerReindex() {
        AuthContext.requireAdmin();
        return ApiResponse.success(animeReindexService.triggerReindex());
    }

    @Operation(summary = "查询番剧搜索索引状态与最近全量重建进度")
    @GetMapping("/status")
    public ApiResponse<SearchIndexStatusVO> getIndexStatus() {
        AuthContext.requireAdmin();
        return ApiResponse.success(animeReindexService.getIndexStatus());
    }

    @Operation(summary = "手动批量同步指定番剧搜索索引")
    @PostMapping("/sync")
    public ApiResponse<ManualSyncResultVO> syncAnimes(@Valid @RequestBody ManualSyncAnimesRequest request) {
        AuthContext.requireAdmin();
        return ApiResponse.success(animeIndexSyncService.syncAnimes(request.animeIds()));
    }
}
