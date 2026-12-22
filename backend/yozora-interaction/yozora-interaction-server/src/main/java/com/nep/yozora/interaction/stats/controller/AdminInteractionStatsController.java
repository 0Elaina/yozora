package com.nep.yozora.interaction.stats.controller;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.interaction.stats.model.vo.InteractionStatsVO;
import com.nep.yozora.interaction.stats.service.InteractionStatsService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;

/**
 * 管理端社区互动统计控制器
 */
@Tag(name = "社区互动统计接口")
@Validated
@RestController
@RequestMapping("/api/v1/admin/interactions/stats")
@RequiredArgsConstructor
public class AdminInteractionStatsController {

    private final InteractionStatsService interactionStatsService;

    @Operation(summary = "查询社区互动概览与近 N 天趋势统计")
    @GetMapping
    public ApiResponse<InteractionStatsVO> getInteractionStats(
            @RequestParam(defaultValue = "7") @Min(value = 1, message = "统计天数至少为 1") @Max(value = 30, message = "统计天数最多为 30") int days) {
        AuthContext.requireAdmin();
        return ApiResponse.success(interactionStatsService.getInteractionStats(days));
    }
}
