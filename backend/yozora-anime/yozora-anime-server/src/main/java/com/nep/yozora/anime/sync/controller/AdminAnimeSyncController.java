package com.nep.yozora.anime.sync.controller;

import java.util.List;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.anime.sync.model.dto.BatchImportAnimeRequest;
import com.nep.yozora.anime.sync.model.dto.BatchSyncAnimeRequest;
import com.nep.yozora.anime.sync.model.dto.ExternalSearchQuery;
import com.nep.yozora.anime.sync.model.dto.ImportAnimeRequest;
import com.nep.yozora.anime.sync.model.dto.SyncJobPageQuery;
import com.nep.yozora.anime.sync.model.enums.ExternalSource;
import com.nep.yozora.anime.sync.model.vo.AnimeSyncJobDetailVO;
import com.nep.yozora.anime.sync.model.vo.AnimeSyncJobVO;
import com.nep.yozora.anime.sync.model.vo.AnimeSyncResultVO;
import com.nep.yozora.anime.sync.model.vo.ExternalAnimeCandidateVO;
import com.nep.yozora.anime.sync.model.vo.ExternalAnimePreviewVO;
import com.nep.yozora.anime.sync.model.vo.ExternalCalendarDayVO;
import com.nep.yozora.anime.sync.service.AnimeExternalQueryService;
import com.nep.yozora.anime.sync.service.AnimeSyncCoreService;
import com.nep.yozora.anime.sync.service.AnimeSyncJobService;
import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.common.core.response.PageResult;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;

@Validated
@RestController
@RequestMapping("/api/v1/admin/anime-sync")
@RequiredArgsConstructor
@Tag(name = "管理端番剧外源同步", description = "外部数据源搜索预览、单部与批量导入、批量同步及同步任务查询接口")
public class AdminAnimeSyncController {

    private final AnimeExternalQueryService externalQueryService;
    private final AnimeSyncCoreService syncCoreService;
    private final AnimeSyncJobService syncJobService;

    @Operation(summary = "搜索外部源候选番剧（回显本站是否已导入）")
    @GetMapping("/search")
    public ApiResponse<PageResult<ExternalAnimeCandidateVO>> searchExternal(@Valid ExternalSearchQuery query) {
        AuthContext.requireAdmin();
        return ApiResponse.success(externalQueryService.searchExternal(query));
    }

    @Operation(summary = "获取外部源当季每日放送表（回显本站是否已导入）")
    @GetMapping("/calendar")
    public ApiResponse<List<ExternalCalendarDayVO>> getExternalCalendar(
            @RequestParam(defaultValue = "BANGUMI") ExternalSource source) {
        AuthContext.requireAdmin();
        return ApiResponse.success(externalQueryService.getExternalCalendar(source));
    }

    @Operation(summary = "预览单部外部番剧详情、命中标签与分集列表")
    @GetMapping("/preview")
    public ApiResponse<ExternalAnimePreviewVO> previewExternal(
            @RequestParam(defaultValue = "BANGUMI") ExternalSource source,
            @RequestParam @NotBlank(message = "外部番剧 ID 不能为空") @Size(max = 64, message = "外部番剧 ID 不能超过 64 个字符") String externalId) {
        AuthContext.requireAdmin();
        return ApiResponse.success(externalQueryService.previewExternal(source, externalId));
    }

    @Operation(summary = "单部导入外部番剧（同步返回导入结果，默认落草稿）")
    @PostMapping("/import")
    public ApiResponse<AnimeSyncResultVO> importAnime(@Valid @RequestBody ImportAnimeRequest request) {
        Long operatorId = AuthContext.requireAdmin().accountId();
        return ApiResponse.success(syncCoreService.importAnime(request, operatorId));
    }

    @Operation(summary = "提交批量导入外部番剧异步任务")
    @PostMapping("/batch-import")
    public ApiResponse<AnimeSyncJobVO> submitBatchImport(@Valid @RequestBody BatchImportAnimeRequest request) {
        AuthContext.requireAdmin();
        return ApiResponse.success(syncJobService.submitBatchImport(request));
    }

    @Operation(summary = "提交批量增量同步异步任务")
    @PostMapping("/batch-sync")
    public ApiResponse<AnimeSyncJobVO> submitBatchSync(@Valid @RequestBody BatchSyncAnimeRequest request) {
        AuthContext.requireAdmin();
        return ApiResponse.success(syncJobService.submitBatchSync(request));
    }

    @Operation(summary = "分页查询批量与定时同步任务历史")
    @GetMapping("/jobs")
    public ApiResponse<PageResult<AnimeSyncJobVO>> pageJobs(@Valid SyncJobPageQuery query) {
        AuthContext.requireAdmin();
        return ApiResponse.success(syncJobService.pageJobs(query));
    }

    @Operation(summary = "查询同步任务详情及逐条结果明细")
    @GetMapping("/jobs/{jobId}")
    public ApiResponse<AnimeSyncJobDetailVO> getJobDetail(
            @PathVariable @Positive(message = "任务 ID 必须大于 0") Long jobId) {
        AuthContext.requireAdmin();
        return ApiResponse.success(syncJobService.getJobDetail(jobId));
    }
}
