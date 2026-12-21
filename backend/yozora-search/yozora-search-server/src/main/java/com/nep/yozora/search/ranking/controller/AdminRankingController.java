package com.nep.yozora.search.ranking.controller;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.search.ranking.model.vo.RankingCacheEvictVO;
import com.nep.yozora.search.ranking.service.AnimeRankingService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/admin/rankings/animes")
@RequiredArgsConstructor
@Tag(name = "管理端-番剧排行榜缓存", description = "管理端番剧排行榜缓存手动刷新接口")
public class AdminRankingController {

    private final AnimeRankingService animeRankingService;

    @Operation(summary = "手动刷新全站番剧排行榜缓存")
    @DeleteMapping("/cache")
    public ApiResponse<RankingCacheEvictVO> evictRankingCache() {
        AuthContext.requireAdmin();
        return ApiResponse.success(animeRankingService.evictRankingCache());
    }
}
