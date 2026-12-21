package com.nep.yozora.anime.api.client;

import java.util.List;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import com.nep.yozora.anime.api.model.dto.AnimeBatchQueryRequest;
import com.nep.yozora.anime.api.model.dto.AnimeIndexDocumentDTO;
import com.nep.yozora.anime.api.model.dto.AnimeIndexScanRequest;
import com.nep.yozora.anime.api.model.dto.AnimeInternalSummaryDTO;
import com.nep.yozora.common.core.response.ApiResponse;

import jakarta.validation.Valid;

@FeignClient(name = "yozora-anime", contextId = "animeInternalClient", path = "/internal/v1/animes")
public interface AnimeInternalClient {

    /**
     * 查询单个番剧内部摘要信息
     *
     * @param animeId 番剧ID
     * @return 番剧内部摘要DTO响应
     */
    @GetMapping("/{animeId}")
    ApiResponse<AnimeInternalSummaryDTO> getAnime(@PathVariable Long animeId);

    /**
     * 批量查询番剧内部摘要信息
     *
     * @param request 番剧批量查询请求
     * @return 番剧内部摘要DTO列表响应
     */
    @PostMapping("/batch-query")
    ApiResponse<List<AnimeInternalSummaryDTO>> batchGetAnimes(@Valid @RequestBody AnimeBatchQueryRequest request);

    /**
     * 批量查询已上架番剧索引文档快照（未上架或已逻辑删除记录自动省略）
     *
     * @param request 番剧批量查询请求
     * @return 已上架番剧索引文档快照列表响应
     */
    @PostMapping("/search-docs/batch-query")
    ApiResponse<List<AnimeIndexDocumentDTO>> batchGetSearchDocuments(@Valid @RequestBody AnimeBatchQueryRequest request);

    /**
     * 按主键升序游标扫描已上架番剧索引文档快照（用于全量索引重建）
     *
     * @param request 游标扫描请求
     * @return 按主键升序排列的已上架番剧索引文档快照列表响应
     */
    @PostMapping("/search-docs/scan")
    ApiResponse<List<AnimeIndexDocumentDTO>> scanPublishedSearchDocuments(
            @Valid @RequestBody AnimeIndexScanRequest request);
}
