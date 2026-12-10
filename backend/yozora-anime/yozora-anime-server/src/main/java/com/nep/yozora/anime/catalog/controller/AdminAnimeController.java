package com.nep.yozora.anime.catalog.controller;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.anime.catalog.model.dto.AnimePageQuery;
import com.nep.yozora.anime.catalog.model.dto.BatchDeleteAnimesRequest;
import com.nep.yozora.anime.catalog.model.dto.BatchUpdateAnimePublishStatusRequest;
import com.nep.yozora.anime.catalog.model.dto.SaveAnimeRequest;
import com.nep.yozora.anime.catalog.model.dto.UpdateAnimePublishStatusRequest;
import com.nep.yozora.anime.catalog.model.vo.AnimeManageDetailVO;
import com.nep.yozora.anime.catalog.model.vo.AnimeManageListVO;
import com.nep.yozora.anime.catalog.service.AnimeManageService;
import com.nep.yozora.anime.catalog.service.AnimePublishService;
import com.nep.yozora.anime.catalog.service.AnimeQueryService;
import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.common.core.response.PageResult;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

/**
 * 管理端番剧目录管理控制器
 */
@Tag(name = "番剧管理接口")
@Validated
@RestController
@RequestMapping("/api/v1/admin/animes")
@RequiredArgsConstructor
public class AdminAnimeController {

    private final AnimeQueryService animeQueryService;
    private final AnimeManageService animeManageService;
    private final AnimePublishService animePublishService;

    /**
     * 分页查询管理端番剧列表
     *
     * @param query 管理端番剧分页查询参数
     * @return 管理端番剧分页响应
     */
    @Operation(summary = "分页查询管理端番剧列表")
    @GetMapping
    public ApiResponse<PageResult<AnimeManageListVO>> pageManageAnimes(
            @Valid @ParameterObject @ModelAttribute AnimePageQuery query) {
        AuthContext.requireAdmin();
        return ApiResponse.success(animeQueryService.pageManageAnimes(query));
    }

    /**
     * 查询管理端指定番剧详情
     *
     * @param animeId 番剧 ID
     * @return 管理端番剧详情响应
     */
    @Operation(summary = "查询管理端番剧详情")
    @GetMapping("/{animeId}")
    public ApiResponse<AnimeManageDetailVO> getManageAnimeDetail(
            @PathVariable @Positive(message = "番剧 ID 必须大于 0") Long animeId) {
        AuthContext.requireAdmin();
        return ApiResponse.success(animeQueryService.getManageAnimeDetail(animeId));
    }

    /**
     * 新增番剧
     *
     * @param request 番剧保存请求参数
     * @return 新增番剧 ID 响应
     */
    @Operation(summary = "新增番剧")
    @PostMapping
    public ApiResponse<String> createAnime(@Valid @RequestBody SaveAnimeRequest request) {
        AuthContext.requireAdmin();
        return ApiResponse.success(animeManageService.createAnime(request));
    }

    /**
     * 编辑指定番剧信息
     *
     * @param animeId 番剧 ID
     * @param request 番剧保存请求参数
     * @return 空成功响应
     */
    @Operation(summary = "编辑番剧")
    @PutMapping("/{animeId}")
    public ApiResponse<Void> updateAnime(
            @PathVariable @Positive(message = "番剧 ID 必须大于 0") Long animeId,
            @Valid @RequestBody SaveAnimeRequest request) {
        AuthContext.requireAdmin();
        animeManageService.updateAnime(animeId, request);
        return ApiResponse.success();
    }

    /**
     * 更新单个番剧上下架状态
     *
     * @param animeId 番剧 ID
     * @param request 上下架状态更新请求参数
     * @return 空成功响应
     */
    @Operation(summary = "更新单个番剧上下架状态")
    @PutMapping("/{animeId}/publish-status")
    public ApiResponse<Void> updatePublishStatus(
            @PathVariable @Positive(message = "番剧 ID 必须大于 0") Long animeId,
            @Valid @RequestBody UpdateAnimePublishStatusRequest request) {
        AuthContext.requireAdmin();
        animePublishService.updatePublishStatus(animeId, request);
        return ApiResponse.success();
    }

    /**
     * 批量更新番剧上下架状态
     *
     * @param request 批量上下架状态更新请求参数
     * @return 空成功响应
     */
    @Operation(summary = "批量更新番剧上下架状态")
    @PutMapping("/batch-publish-status")
    public ApiResponse<Void> batchUpdatePublishStatus(
            @Valid @RequestBody BatchUpdateAnimePublishStatusRequest request) {
        AuthContext.requireAdmin();
        animePublishService.batchUpdatePublishStatus(request);
        return ApiResponse.success();
    }

    /**
     * 逻辑删除单个未发布番剧
     *
     * @param animeId 番剧 ID
     * @return 空成功响应
     */
    @Operation(summary = "删除单个番剧")
    @DeleteMapping("/{animeId}")
    public ApiResponse<Void> deleteAnime(
            @PathVariable @Positive(message = "番剧 ID 必须大于 0") Long animeId) {
        AuthContext.requireAdmin();
        animeManageService.deleteAnime(animeId);
        return ApiResponse.success();
    }

    /**
     * 批量逻辑删除未发布番剧
     *
     * @param request 批量删除番剧请求参数
     * @return 空成功响应
     */
    @Operation(summary = "批量删除番剧")
    @PostMapping("/batch-delete")
    public ApiResponse<Void> batchDeleteAnimes(
            @Valid @RequestBody BatchDeleteAnimesRequest request) {
        AuthContext.requireAdmin();
        animeManageService.batchDeleteAnimes(request);
        return ApiResponse.success();
    }
}
