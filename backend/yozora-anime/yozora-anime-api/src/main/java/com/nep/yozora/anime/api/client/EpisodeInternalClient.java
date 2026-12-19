package com.nep.yozora.anime.api.client;

import java.util.List;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import com.nep.yozora.anime.api.model.dto.EpisodeBatchQueryRequest;
import com.nep.yozora.anime.api.model.dto.EpisodeInternalSummaryDTO;
import com.nep.yozora.common.core.response.ApiResponse;

import jakarta.validation.Valid;

@FeignClient(name = "yozora-anime", contextId = "episodeInternalClient", path = "/internal/v1/episodes")
public interface EpisodeInternalClient {
    /**
     * 查询单个分集内部摘要信息
     *
     * @param episodeId 分集 ID
     * @return 分集内部摘要 DTO 响应
     */
    @GetMapping("/{episodeId}")
    ApiResponse<EpisodeInternalSummaryDTO> getEpisode(@PathVariable Long episodeId);

    /**
     * 批量查询分集内部摘要信息
     *
     * @param request 分集批量查询请求
     * @return 分集内部摘要 DTO 列表响应
     */
    @PostMapping("/batch-query")
    ApiResponse<List<EpisodeInternalSummaryDTO>> batchGetEpisodes(@Valid @RequestBody EpisodeBatchQueryRequest request);
}
