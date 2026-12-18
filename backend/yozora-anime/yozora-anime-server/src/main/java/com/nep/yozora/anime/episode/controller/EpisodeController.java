package com.nep.yozora.anime.episode.controller;

import java.util.List;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.anime.episode.model.enums.EpisodeType;
import com.nep.yozora.anime.episode.model.vo.EpisodeDetailVO;
import com.nep.yozora.anime.episode.model.vo.EpisodeListVO;
import com.nep.yozora.anime.episode.model.vo.EpisodePlayVO;
import com.nep.yozora.anime.episode.service.EpisodeQueryService;
import com.nep.yozora.anime.episode.service.EpisodeVideoQueryService;
import com.nep.yozora.common.core.response.ApiResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

/**
 * C 端分集公开查询控制器
 */
@Tag(name = "分集公开接口")
@Validated
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class EpisodeController {

    private final EpisodeQueryService episodeQueryService;
    private final EpisodeVideoQueryService episodeVideoQueryService;

    /**
     * 查询指定已上架番剧的公开分集列表
     *
     * @param animeId     番剧 ID
     * @param episodeType 分集类型筛选，为空时返回全部类型
     * @return 公开分集列表响应
     */
    @Operation(summary = "查询番剧公开分集列表")
    @GetMapping("/animes/{animeId}/episodes")
    public ApiResponse<List<EpisodeListVO>> listPublicEpisodes(
            @PathVariable @Positive(message = "番剧 ID 必须大于 0") Long animeId,
            @RequestParam(required = false) EpisodeType episodeType) {
        return ApiResponse.success(episodeQueryService.listPublicEpisodes(animeId, episodeType));
    }

    /**
     * 查询指定已上架分集的公开播放详情
     *
     * @param episodeId 分集 ID
     * @return 公开分集详情响应
     */
    @Operation(summary = "查询公开分集详情")
    @GetMapping("/episodes/{episodeId}")
    public ApiResponse<EpisodeDetailVO> getPublicEpisodeDetail(
            @PathVariable @Positive(message = "分集 ID 必须大于 0") Long episodeId) {
        return ApiResponse.success(episodeQueryService.getPublicEpisodeDetail(episodeId));
    }

    /**
     * 查询指定已上架分集的公开 HLS 播放源
     *
     * @param episodeId 分集 ID
     * @return 公开分集播放源响应
     */
    @Operation(summary = "查询公开分集播放源")
    @GetMapping("/episodes/{episodeId}/play")
    public ApiResponse<EpisodePlayVO> getPublicEpisodePlayInfo(
            @PathVariable @Positive(message = "分集 ID 必须大于 0") Long episodeId) {
        return ApiResponse.success(episodeVideoQueryService.getPublicEpisodePlayInfo(episodeId));
    }
}
