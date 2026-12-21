package com.nep.yozora.interaction.api.client;

import java.util.List;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.interaction.api.model.dto.AnimeStatsBatchQueryRequest;
import com.nep.yozora.interaction.api.model.dto.AnimeStatsInternalDTO;

import jakarta.validation.Valid;

@FeignClient(name = "yozora-interaction", contextId = "interactionInternalClient", path = "/internal/v1/stats")
public interface InteractionInternalClient {

    /**
     * 批量查询番剧互动统计快照（尚未产生统计行的番剧自动省略）
     *
     * @param request 批量查询请求
     * @return 番剧互动统计列表响应
     */
    @PostMapping("/animes/batch-query")
    ApiResponse<List<AnimeStatsInternalDTO>> batchGetAnimeStats(@Valid @RequestBody AnimeStatsBatchQueryRequest request);
}
