package com.nep.yozora.anime.catalog.controller;

import java.util.List;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.anime.catalog.model.dto.AnimePublicQuery;
import com.nep.yozora.anime.catalog.model.vo.AnimeCalendarDayVO;
import com.nep.yozora.anime.catalog.model.vo.AnimeDetailVO;
import com.nep.yozora.anime.catalog.model.vo.AnimeListVO;
import com.nep.yozora.anime.catalog.service.AnimeQueryService;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.common.core.response.PageResult;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

/**
 * C 端番剧公开查询控制器
 */
@Tag(name = "番剧公开接口")
@Validated
@RestController
@RequestMapping("/api/v1/animes")
@RequiredArgsConstructor
public class AnimeController {

    private final AnimeQueryService animeQueryService;

    /**
     * 按公开检索条件分页查询已发布番剧列表
     *
     * @param query 番剧公开检索查询参数
     * @return 番剧列表分页响应
     */
    @Operation(summary = "分页检索公开番剧列表")
    @GetMapping
    public ApiResponse<PageResult<AnimeListVO>> pagePublicAnimes(
            @Valid @ParameterObject @ModelAttribute AnimePublicQuery query) {
        return ApiResponse.success(animeQueryService.pagePublicAnimes(query));
    }

    /**
     * 查询按星期分组的连载中番剧放送日历
     *
     * @return 放送日历按天分组视图列表响应
     */
    @Operation(summary = "查询追番放送日历")
    @GetMapping("/calendar")
    public ApiResponse<List<AnimeCalendarDayVO>> listCalendar() {
        return ApiResponse.success(animeQueryService.listCalendar());
    }

    /**
     * 查询指定已发布番剧的公开详情
     *
     * @param animeId 番剧 ID
     * @return 番剧详情视图响应
     */
    @Operation(summary = "查询公开番剧详情")
    @GetMapping("/{animeId}")
    public ApiResponse<AnimeDetailVO> getPublicAnimeDetail(
            @PathVariable @Positive(message = "番剧 ID 必须大于 0") Long animeId) {
        return ApiResponse.success(animeQueryService.getPublicAnimeDetail(animeId));
    }
}
