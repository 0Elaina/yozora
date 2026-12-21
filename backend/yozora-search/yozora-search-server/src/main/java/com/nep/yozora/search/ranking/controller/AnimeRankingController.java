package com.nep.yozora.search.ranking.controller;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.search.ranking.model.dto.AnimeRankingQuery;
import com.nep.yozora.search.ranking.model.vo.AnimeRankingVO;
import com.nep.yozora.search.ranking.service.AnimeRankingService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@Validated
@RestController
@RequestMapping("/api/v1/rankings/animes")
@RequiredArgsConstructor
@Tag(name = "番剧排行榜", description = "C 端多维度番剧排行榜查询接口")
public class AnimeRankingController {

    private final AnimeRankingService animeRankingService;

    @Operation(summary = "查询多维度番剧排行榜")
    @GetMapping
    public ApiResponse<AnimeRankingVO> getAnimeRanking(
            @ParameterObject @Valid AnimeRankingQuery query) {
        return ApiResponse.success(animeRankingService.getAnimeRanking(query));
    }
}
