package com.nep.yozora.interaction.overview.controller;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.common.core.context.AuthAccount;
import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.interaction.overview.model.vo.AnimeInteractionOverviewVO;
import com.nep.yozora.interaction.overview.service.AnimeOverviewService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

@Tag(name = "番剧互动概览接口")
@Validated
@RestController
@RequestMapping("/api/v1/interactions/animes")
@RequiredArgsConstructor
public class AnimeOverviewController {
    private final AnimeOverviewService animeOverviewService;

    /**
     * 查询番剧详情页互动概览
     *
     * @param animeId 番剧 ID
     * @return 番剧互动概览 VO 响应
     */
    @Operation(summary = "查询番剧详情页互动概览")
    @GetMapping("/{animeId}")
    public ApiResponse<AnimeInteractionOverviewVO> getAnimeOverview(
            @PathVariable @Positive(message = "番剧 ID 必须大于 0") Long animeId) {
        // 提取当前登录用户 ID，未登录或非用户账号时为 null
        AuthAccount account = AuthContext.currentAccount();
        Long userId = account != null && account.isUserAccount() ? account.accountId() : null;
        return ApiResponse.success(animeOverviewService.getAnimeOverview(animeId, userId));
    }
}
