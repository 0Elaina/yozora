package com.nep.yozora.anime.episode.controller;

import java.util.List;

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

import com.nep.yozora.anime.episode.model.dto.BatchCreateEpisodesRequest;
import com.nep.yozora.anime.episode.model.dto.BatchDeleteEpisodesRequest;
import com.nep.yozora.anime.episode.model.dto.BatchUpdateEpisodePublishStatusRequest;
import com.nep.yozora.anime.episode.model.dto.EpisodeManageQuery;
import com.nep.yozora.anime.episode.model.dto.ReorderEpisodesRequest;
import com.nep.yozora.anime.episode.model.dto.SaveEpisodeRequest;
import com.nep.yozora.anime.episode.model.dto.UpdateEpisodePublishStatusRequest;
import com.nep.yozora.anime.episode.model.vo.BatchCreateEpisodesVO;
import com.nep.yozora.anime.episode.model.vo.EpisodeManageDetailVO;
import com.nep.yozora.anime.episode.model.vo.EpisodeManageListVO;
import com.nep.yozora.anime.episode.service.EpisodeLifecycleService;
import com.nep.yozora.anime.episode.service.EpisodeManageService;
import com.nep.yozora.anime.episode.service.EpisodeQueryService;
import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.response.ApiResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

/**
 * 管理端番剧分集管理控制器
 */
@Tag(name = "分集管理接口")
@Validated
@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
public class AdminEpisodeController {

    private final EpisodeQueryService episodeQueryService;
    private final EpisodeManageService episodeManageService;
    private final EpisodeLifecycleService episodeLifecycleService;

    /**
     * 查询管理端指定番剧的分集列表
     *
     * @param animeId 番剧 ID
     * @param query   筛选条件
     * @return 管理端分集列表响应
     */
    @Operation(summary = "查询管理端番剧分集列表")
    @GetMapping("/animes/{animeId}/episodes")
    public ApiResponse<List<EpisodeManageListVO>> listManageEpisodes(
            @PathVariable @Positive(message = "番剧 ID 必须大于 0") Long animeId,
            @Valid @ParameterObject @ModelAttribute EpisodeManageQuery query) {
        AuthContext.requireAdmin();
        return ApiResponse.success(episodeQueryService.listManageEpisodes(animeId, query));
    }

    /**
     * 查询管理端指定分集详情
     *
     * @param episodeId 分集 ID
     * @return 管理端分集详情响应
     */
    @Operation(summary = "查询管理端分集详情")
    @GetMapping("/episodes/{episodeId}")
    public ApiResponse<EpisodeManageDetailVO> getManageEpisodeDetail(
            @PathVariable @Positive(message = "分集 ID 必须大于 0") Long episodeId) {
        AuthContext.requireAdmin();
        return ApiResponse.success(episodeQueryService.getManageEpisodeDetail(episodeId));
    }

    /**
     * 新增单个分集
     *
     * @param animeId 番剧 ID
     * @param request 分集保存请求参数
     * @return 新建分集 ID 响应
     */
    @Operation(summary = "新增单个分集")
    @PostMapping("/animes/{animeId}/episodes")
    public ApiResponse<String> createEpisode(
            @PathVariable @Positive(message = "番剧 ID 必须大于 0") Long animeId,
            @Valid @RequestBody SaveEpisodeRequest request) {
        AuthContext.requireAdmin();
        return ApiResponse.success(episodeManageService.createEpisode(animeId, request));
    }

    /**
     * 批量新增分集
     *
     * @param animeId 番剧 ID
     * @param request 批量新增分集请求参数
     * @return 批量新增结果摘要响应
     */
    @Operation(summary = "批量新增分集")
    @PostMapping("/animes/{animeId}/episodes/batch")
    public ApiResponse<BatchCreateEpisodesVO> batchCreateEpisodes(
            @PathVariable @Positive(message = "番剧 ID 必须大于 0") Long animeId,
            @Valid @RequestBody BatchCreateEpisodesRequest request) {
        AuthContext.requireAdmin();
        return ApiResponse.success(episodeManageService.batchCreateEpisodes(animeId, request));
    }

    /**
     * 编辑指定分集信息
     *
     * @param episodeId 分集 ID
     * @param request   分集保存请求参数
     * @return 空成功响应
     */
    @Operation(summary = "编辑单个分集")
    @PutMapping("/episodes/{episodeId}")
    public ApiResponse<Void> updateEpisode(
            @PathVariable @Positive(message = "分集 ID 必须大于 0") Long episodeId,
            @Valid @RequestBody SaveEpisodeRequest request) {
        AuthContext.requireAdmin();
        episodeManageService.updateEpisode(episodeId, request);
        return ApiResponse.success();
    }

    /**
     * 批量调整指定番剧下分集的排序权重
     *
     * @param animeId 番剧 ID
     * @param request 批量调序请求参数
     * @return 空成功响应
     */
    @Operation(summary = "批量调整分集排序")
    @PutMapping("/animes/{animeId}/episodes/reorder")
    public ApiResponse<Void> reorderEpisodes(
            @PathVariable @Positive(message = "番剧 ID 必须大于 0") Long animeId,
            @Valid @RequestBody ReorderEpisodesRequest request) {
        AuthContext.requireAdmin();
        episodeManageService.reorderEpisodes(animeId, request);
        return ApiResponse.success();
    }

    /**
     * 更新单个分集上下架状态
     *
     * @param episodeId 分集 ID
     * @param request   上下架状态更新请求参数
     * @return 空成功响应
     */
    @Operation(summary = "更新单个分集上下架状态")
    @PutMapping("/episodes/{episodeId}/publish-status")
    public ApiResponse<Void> updatePublishStatus(
            @PathVariable @Positive(message = "分集 ID 必须大于 0") Long episodeId,
            @Valid @RequestBody UpdateEpisodePublishStatusRequest request) {
        AuthContext.requireAdmin();
        episodeLifecycleService.updatePublishStatus(episodeId, request);
        return ApiResponse.success();
    }

    /**
     * 批量更新分集上下架状态
     *
     * @param request 批量上下架状态更新请求参数
     * @return 空成功响应
     */
    @Operation(summary = "批量更新分集上下架状态")
    @PutMapping("/episodes/batch-publish-status")
    public ApiResponse<Void> batchUpdatePublishStatus(
            @Valid @RequestBody BatchUpdateEpisodePublishStatusRequest request) {
        AuthContext.requireAdmin();
        episodeLifecycleService.batchUpdatePublishStatuses(request);
        return ApiResponse.success();
    }

    /**
     * 逻辑删除单个非上架分集
     *
     * @param episodeId 分集 ID
     * @return 空成功响应
     */
    @Operation(summary = "删除单个分集")
    @DeleteMapping("/episodes/{episodeId}")
    public ApiResponse<Void> deleteEpisode(
            @PathVariable @Positive(message = "分集 ID 必须大于 0") Long episodeId) {
        AuthContext.requireAdmin();
        episodeLifecycleService.deleteEpisode(episodeId);
        return ApiResponse.success();
    }

    /**
     * 批量逻辑删除非上架分集
     *
     * @param request 批量删除分集请求参数
     * @return 空成功响应
     */
    @Operation(summary = "批量删除分集")
    @PostMapping("/episodes/batch-delete")
    public ApiResponse<Void> batchDeleteEpisodes(
            @Valid @RequestBody BatchDeleteEpisodesRequest request) {
        AuthContext.requireAdmin();
        episodeLifecycleService.batchDeleteEpisodes(request);
        return ApiResponse.success();
    }
}
