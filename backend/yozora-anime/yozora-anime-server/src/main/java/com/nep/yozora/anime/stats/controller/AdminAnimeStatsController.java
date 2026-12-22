package com.nep.yozora.anime.stats.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.anime.stats.model.vo.AnimeStatsVO;
import com.nep.yozora.anime.stats.service.AnimeStatsService;
import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.response.ApiResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * 管理端番剧概览统计控制器
 */
@Tag(name = "番剧管理接口")
@RestController
@RequestMapping("/api/v1/admin/animes/stats")
@RequiredArgsConstructor
public class AdminAnimeStatsController {

    private final AnimeStatsService animeStatsService;

    @Operation(summary = "查询番剧目录、分集与外源同步概览统计")
    @GetMapping
    public ApiResponse<AnimeStatsVO> getAnimeStats() {
        AuthContext.requireAdmin();
        return ApiResponse.success(animeStatsService.getAnimeStats());
    }
}
