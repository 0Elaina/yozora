package com.nep.yozora.anime.sync.controller;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.anime.sync.model.dto.SaveExternalMappingRequest;
import com.nep.yozora.anime.sync.model.dto.SyncAnimeRequest;
import com.nep.yozora.anime.sync.model.dto.UpdateExternalAutoSyncRequest;
import com.nep.yozora.anime.sync.model.enums.ExternalSource;
import com.nep.yozora.anime.sync.model.vo.AnimeExternalMappingVO;
import com.nep.yozora.anime.sync.model.vo.AnimeSyncResultVO;
import com.nep.yozora.anime.sync.service.AnimeExternalMappingService;
import com.nep.yozora.anime.sync.service.AnimeSyncCoreService;
import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.response.ApiResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

@Validated
@RestController
@RequestMapping("/api/v1/admin/animes/{animeId}")
@RequiredArgsConstructor
@Tag(name = "管理端番剧外源映射与单番同步", description = "单部番剧外源映射绑定管理与手动同步刷新接口")
public class AdminAnimeExternalMappingController {

    private final AnimeExternalMappingService externalMappingService;
    private final AnimeSyncCoreService syncCoreService;

    @Operation(summary = "查询指定番剧的外部数据源映射")
    @GetMapping("/external-mapping")
    public ApiResponse<AnimeExternalMappingVO> getMapping(
            @PathVariable @Positive(message = "番剧 ID 必须大于 0") Long animeId,
            @RequestParam(defaultValue = "BANGUMI") ExternalSource source) {
        AuthContext.requireAdmin();
        return ApiResponse.success(externalMappingService.getMapping(animeId, source));
    }

    @Operation(summary = "绑定或更新指定番剧的外部数据源映射与自动追更开关")
    @PutMapping("/external-mapping")
    public ApiResponse<AnimeExternalMappingVO> saveMapping(
            @PathVariable @Positive(message = "番剧 ID 必须大于 0") Long animeId,
            @Valid @RequestBody SaveExternalMappingRequest request) {
        AuthContext.requireAdmin();
        return ApiResponse.success(externalMappingService.saveMapping(animeId, request));
    }

    @Operation(summary = "按当前外部条目 ID 条件切换自动追更开关")
    @PutMapping("/external-mapping/auto-sync")
    public ApiResponse<AnimeExternalMappingVO> updateAutoSync(
            @PathVariable @Positive(message = "番剧 ID 必须大于 0") Long animeId,
            @Valid @RequestBody UpdateExternalAutoSyncRequest request) {
        AuthContext.requireAdmin();
        return ApiResponse.success(externalMappingService.updateAutoSync(animeId, request));
    }

    @Operation(summary = "解除指定番剧的外部数据源映射")
    @DeleteMapping("/external-mapping")
    public ApiResponse<Void> deleteMapping(
            @PathVariable @Positive(message = "番剧 ID 必须大于 0") Long animeId,
            @RequestParam(defaultValue = "BANGUMI") ExternalSource source) {
        AuthContext.requireAdmin();
        externalMappingService.deleteMapping(animeId, source);
        return ApiResponse.success();
    }

    @Operation(summary = "手动同步刷新单部已关联番剧（同步返回结果）")
    @PostMapping("/sync")
    public ApiResponse<AnimeSyncResultVO> syncAnime(
            @PathVariable @Positive(message = "番剧 ID 必须大于 0") Long animeId,
            @Valid @RequestBody(required = false) SyncAnimeRequest request) {
        Long operatorId = AuthContext.requireAdmin().accountId();
        SyncAnimeRequest effective = request != null ? request : new SyncAnimeRequest(null, null, null, null);
        return ApiResponse.success(syncCoreService.syncAnime(animeId, effective, operatorId));
    }
}
