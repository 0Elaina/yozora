package com.nep.yozora.anime.episode.controller;

import java.util.List;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.anime.api.model.dto.EpisodeBatchQueryRequest;
import com.nep.yozora.anime.api.model.dto.EpisodeInternalSummaryDTO;
import com.nep.yozora.anime.episode.service.EpisodeInternalQueryService;
import com.nep.yozora.common.core.response.ApiResponse;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

@Hidden
@Validated
@RestController
@RequestMapping("/internal/v1/episodes")
@RequiredArgsConstructor
public class InternalEpisodeController {
    private final EpisodeInternalQueryService episodeInternalQueryService;

    /**
     * 查询单个分集内部摘要信息
     *
     * @param episodeId 分集 ID
     * @return 分集内部摘要 DTO 响应
     */
    @GetMapping("/{episodeId}")
    public ApiResponse<EpisodeInternalSummaryDTO> getEpisode(
            @PathVariable @Positive(message = "分集 ID 必须大于 0") Long episodeId) {
        return ApiResponse.success(
                episodeInternalQueryService.getInternalEpisode(episodeId));
    }

    /**
     * 批量查询分集内部摘要信息
     *
     * @param request 分集批量查询请求
     * @return 分集内部摘要 DTO 列表响应
     */
    @PostMapping("/batch-query")
    public ApiResponse<List<EpisodeInternalSummaryDTO>> batchGetEpisodes(
            @Valid @RequestBody EpisodeBatchQueryRequest request) {
        return ApiResponse.success(
                episodeInternalQueryService.batchGetInternalEpisodes(request.episodeIds()));
    }

}
