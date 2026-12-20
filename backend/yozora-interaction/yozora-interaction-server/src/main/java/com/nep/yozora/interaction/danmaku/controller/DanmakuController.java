package com.nep.yozora.interaction.danmaku.controller;

import java.util.List;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.common.core.context.AuthAccount;
import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.interaction.danmaku.model.dto.SendDanmakuRequest;
import com.nep.yozora.interaction.danmaku.model.vo.DanmakuVO;
import com.nep.yozora.interaction.danmaku.service.DanmakuService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

/**
 * C 端分集弹幕控制器
 */
@Tag(name = "弹幕接口")
@Validated
@RestController
@RequestMapping("/api/v1/danmakus")
@RequiredArgsConstructor
public class DanmakuController {

    private final DanmakuService danmakuService;

    /**
     * 拉取指定分集的公开点播时间轴弹幕列表
     *
     * @param episodeId 分集 ID
     * @return 时间轴弹幕列表响应
     */
    @Operation(summary = "拉取分集时间轴弹幕")
    @GetMapping("/episodes/{episodeId}")
    public ApiResponse<List<DanmakuVO>> listEpisodeDanmakus(
            @PathVariable @Positive(message = "分集 ID 必须大于 0") Long episodeId) {
        AuthAccount account = AuthContext.currentAccount();
        Long currentUserId = account != null && account.isUserAccount() ? account.accountId() : null;
        return ApiResponse.success(danmakuService.listEpisodeDanmakus(episodeId, currentUserId));
    }

    /**
     * 普通用户向指定分集发送弹幕
     *
     * @param episodeId 分集 ID
     * @param request   发送弹幕请求参数
     * @return 新建弹幕响应
     */
    @Operation(summary = "发送分集弹幕")
    @PostMapping("/episodes/{episodeId}")
    public ApiResponse<DanmakuVO> sendDanmaku(
            @PathVariable @Positive(message = "分集 ID 必须大于 0") Long episodeId,
            @Valid @RequestBody SendDanmakuRequest request) {
        return ApiResponse.success(
                danmakuService.sendDanmaku(AuthContext.requireUser().accountId(), episodeId, request));
    }

    /**
     * 普通用户逻辑删除本人发送的可见弹幕
     *
     * @param danmakuId 弹幕 ID
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "删除本人发送的弹幕")
    @DeleteMapping("/{danmakuId}")
    public ApiResponse<Void> deleteOwnDanmaku(
            @PathVariable @Positive(message = "弹幕 ID 必须大于 0") Long danmakuId) {
        danmakuService.deleteOwnDanmaku(AuthContext.requireUser().accountId(), danmakuId);
        return ApiResponse.success();
    }
}
