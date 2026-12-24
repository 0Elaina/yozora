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

import com.nep.yozora.anime.episode.model.dto.BindEpisodeVideoRequest;
import com.nep.yozora.anime.episode.model.dto.EpisodeVideoManageQuery;
import com.nep.yozora.anime.episode.model.vo.BindEpisodeVideoVO;
import com.nep.yozora.anime.episode.model.vo.EpisodeVideoManageItemVO;
import com.nep.yozora.anime.episode.model.vo.EpisodeVideoVO;
import com.nep.yozora.anime.episode.service.EpisodeVideoManageService;
import com.nep.yozora.anime.episode.service.EpisodeVideoQueryService;
import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.common.core.response.PageResult;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

/**
 * 管理端分集视频版本与转码播放源治理控制器
 */
@Tag(name = "分集视频管理接口")
@Validated
@RestController
@RequestMapping("/api/v1/admin/episodes")
@RequiredArgsConstructor
public class AdminEpisodeVideoController {
    private final EpisodeVideoQueryService episodeVideoQueryService;
    private final EpisodeVideoManageService episodeVideoManageService;

    /**
     * 分页查询全局分集视频转码列表（附带番剧与分集摘要信息）
     *
     * @param query 分页与筛选参数
     * @return 分集视频转码分页列表响应
     */
    @Operation(summary = "分页查询全局分集视频转码列表")
    @GetMapping("/videos")
    public ApiResponse<PageResult<EpisodeVideoManageItemVO>> pageVideos(
            @Valid @ParameterObject @ModelAttribute EpisodeVideoManageQuery query) {
        AuthContext.requireAdmin();
        return ApiResponse.success(episodeVideoQueryService.pageManageVideos(query));
    }

    /**
     * 查询指定分集下未废弃的视频版本列表
     *
     * @param episodeId 分集 ID
     * @return 分集视频版本列表响应
     */
    @Operation(summary = "查询分集视频版本列表")
    @GetMapping("/{episodeId}/videos")
    public ApiResponse<List<EpisodeVideoVO>> listVideos(
            @PathVariable @Positive(message = "分集 ID 必须大于 0") Long episodeId) {
        AuthContext.requireAdmin();
        return ApiResponse.success(episodeVideoQueryService.listManageVideos(episodeId));
    }

    /**
     * 为指定分集绑定私有原片并触发 HLS 转码任务
     *
     * @param episodeId 分集 ID
     * @param request   绑定视频请求参数
     * @return 视频版本 ID 响应
     */
    @Operation(summary = "绑定分集视频并触发转码")
    @PostMapping("/{episodeId}/videos")
    public ApiResponse<BindEpisodeVideoVO> bindVideo(
            @PathVariable @Positive(message = "分集 ID 必须大于 0") Long episodeId,
            @Valid @RequestBody BindEpisodeVideoRequest request) {
        AuthContext.requireAdmin();
        return ApiResponse.success(episodeVideoManageService.bindVideo(episodeId, request));
    }

    /**
     * 重试指定分集下失败状态的视频转码记录
     *
     * @param episodeId 分集 ID
     * @param videoId   视频版本 ID
     * @return 空成功响应
     */
    @Operation(summary = "重试失败的分集视频转码")
    @PostMapping("/{episodeId}/videos/{videoId}/retry")
    public ApiResponse<Void> retryVideo(
            @PathVariable @Positive(message = "分集 ID 必须大于 0") Long episodeId,
            @PathVariable @Positive(message = "视频版本 ID 必须大于 0") Long videoId) {
        AuthContext.requireAdmin();
        episodeVideoManageService.retryVideo(episodeId, videoId);
        return ApiResponse.success();
    }

    /**
     * 将冷却期内未删除且已就绪的视频版本切换为分集当前生效播放源
     *
     * @param episodeId 分集 ID
     * @param videoId   目标视频版本 ID
     * @return 空成功响应
     */
    @Operation(summary = "切换分集当前生效视频版本")
    @PutMapping("/{episodeId}/videos/{videoId}/activate")
    public ApiResponse<Void> activateVideo(
            @PathVariable @Positive(message = "分集 ID 必须大于 0") Long episodeId,
            @PathVariable @Positive(message = "视频版本 ID 必须大于 0") Long videoId) {
        AuthContext.requireAdmin();
        episodeVideoManageService.activateVideo(episodeId, videoId);
        return ApiResponse.success();
    }

    /**
     * 解绑分集当前生效视频，使其进入冷却期等待延迟回收
     *
     * @param episodeId 分集 ID
     * @return 空成功响应
     */
    @Operation(summary = "解绑分集当前生效视频")
    @DeleteMapping("/{episodeId}/active-video")
    public ApiResponse<Void> unbindActiveVideo(
            @PathVariable @Positive(message = "分集 ID 必须大于 0") Long episodeId) {
        AuthContext.requireAdmin();
        episodeVideoManageService.unbindActiveVideo(episodeId);
        return ApiResponse.success();
    }

    /**
     * 立即废弃指定分集下非生效且非转码中的视频版本
     *
     * @param episodeId 分集 ID
     * @param videoId   视频版本 ID
     * @return 空成功响应
     */
    @Operation(summary = "废弃非生效分集视频版本")
    @DeleteMapping("/{episodeId}/videos/{videoId}")
    public ApiResponse<Void> deleteVideo(
            @PathVariable @Positive(message = "分集 ID 必须大于 0") Long episodeId,
            @PathVariable @Positive(message = "视频版本 ID 必须大于 0") Long videoId) {
        AuthContext.requireAdmin();
        episodeVideoManageService.deleteVideo(episodeId, videoId);
        return ApiResponse.success();
    }
}
