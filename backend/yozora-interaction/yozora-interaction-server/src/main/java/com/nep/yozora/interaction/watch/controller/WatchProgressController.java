package com.nep.yozora.interaction.watch.controller;

import java.util.List;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.interaction.watch.model.dto.ReportWatchProgressRequest;
import com.nep.yozora.interaction.watch.model.vo.EpisodeProgressVO;
import com.nep.yozora.interaction.watch.service.WatchProgressService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

/**
 * C 端分集播放进度控制器
 */
@Tag(name = "播放进度接口")
@Validated
@RestController
@RequestMapping("/api/v1/watch-progress")
@RequiredArgsConstructor
public class WatchProgressController {

    private final WatchProgressService watchProgressService;

    /**
     * 上报分集播放进度并同步刷新观看历史
     *
     * @param episodeId 分集 ID
     * @param request   上报进度请求
     * @return 更新后的分集播放进度响应
     */
    @Operation(summary = "上报分集播放进度")
    @PutMapping("/{episodeId}")
    public ApiResponse<EpisodeProgressVO> reportProgress(
            @PathVariable @Positive(message = "分集 ID 必须大于 0") Long episodeId,
            @Valid @RequestBody ReportWatchProgressRequest request) {
        return ApiResponse.success(
                watchProgressService.reportProgress(AuthContext.requireUser().accountId(), episodeId, request));
    }

    /**
     * 查询当前用户指定分集的播放进度
     *
     * @param episodeId 分集 ID
     * @return 分集播放进度响应（未看过时 data 为 null）
     */
    @Operation(summary = "查询单集播放进度")
    @GetMapping("/episodes/{episodeId}")
    public ApiResponse<EpisodeProgressVO> getEpisodeProgress(
            @PathVariable @Positive(message = "分集 ID 必须大于 0") Long episodeId) {
        return ApiResponse.success(
                watchProgressService.getEpisodeProgress(AuthContext.requireUser().accountId(), episodeId));
    }

    /**
     * 查询当前用户在指定番剧下的全部分集播放进度
     *
     * @param animeId 番剧 ID
     * @return 分集播放进度列表响应
     */
    @Operation(summary = "查询番剧下全部分集播放进度")
    @GetMapping("/animes/{animeId}")
    public ApiResponse<List<EpisodeProgressVO>> listAnimeProgresses(
            @PathVariable @Positive(message = "番剧 ID 必须大于 0") Long animeId) {
        return ApiResponse.success(
                watchProgressService.listAnimeProgresses(AuthContext.requireUser().accountId(), animeId));
    }
}
