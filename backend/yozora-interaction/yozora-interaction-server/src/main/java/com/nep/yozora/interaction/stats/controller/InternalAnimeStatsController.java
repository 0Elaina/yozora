package com.nep.yozora.interaction.stats.controller;

import java.util.List;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.interaction.api.model.dto.AnimeStatsBatchQueryRequest;
import com.nep.yozora.interaction.api.model.dto.AnimeStatsInternalDTO;
import com.nep.yozora.interaction.stats.service.AnimeStatsInternalQueryService;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@Hidden
@Validated
@RestController
@RequestMapping("/internal/v1/stats")
@RequiredArgsConstructor
public class InternalAnimeStatsController {

    private final AnimeStatsInternalQueryService animeStatsInternalQueryService;

    /**
     * 批量查询番剧互动统计快照
     *
     * @param request 批量查询请求
     * @return 番剧互动统计快照列表响应
     */
    @PostMapping("/animes/batch-query")
    public ApiResponse<List<AnimeStatsInternalDTO>> batchGetAnimeStats(
            @Valid @RequestBody AnimeStatsBatchQueryRequest request) {
        return ApiResponse.success(animeStatsInternalQueryService.batchGetAnimeStats(request.animeIds()));
    }
}
