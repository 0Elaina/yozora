package com.nep.yozora.anime.sync.controller;

import java.util.List;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.anime.sync.model.dto.ExternalSearchQuery;
import com.nep.yozora.anime.sync.model.dto.ImportAnimeRequest;
import com.nep.yozora.anime.sync.model.enums.ExternalSource;
import com.nep.yozora.anime.sync.model.vo.AnimeSyncResultVO;
import com.nep.yozora.anime.sync.model.vo.ExternalAnimeCandidateVO;
import com.nep.yozora.anime.sync.model.vo.ExternalAnimePreviewVO;
import com.nep.yozora.anime.sync.model.vo.ExternalCalendarDayVO;
import com.nep.yozora.anime.sync.service.AnimeExternalQueryService;
import com.nep.yozora.anime.sync.service.AnimeSyncCoreService;
import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.common.core.response.PageResult;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;

@Validated
@RestController
@RequestMapping("/api/v1/admin/anime-sync")
@RequiredArgsConstructor
@Tag(name = "管理端番剧外源同步", description = "外部数据源搜索预览与单部导入接口")
public class AdminAnimeSyncController {

    private final AnimeExternalQueryService externalQueryService;
    private final AnimeSyncCoreService syncCoreService;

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
}
