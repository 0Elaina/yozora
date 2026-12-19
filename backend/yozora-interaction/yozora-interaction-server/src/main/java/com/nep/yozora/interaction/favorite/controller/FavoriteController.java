package com.nep.yozora.interaction.favorite.controller;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.request.PageQuery;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.interaction.favorite.model.vo.FavoriteItemVO;
import com.nep.yozora.interaction.favorite.service.FavoriteService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

/**
 * C 端番剧收藏控制器
 */
@Tag(name = "番剧收藏接口")
@Validated
@RestController
@RequestMapping("/api/v1/favorites")
@RequiredArgsConstructor
public class FavoriteController {

    private final FavoriteService favoriteService;

    /**
     * 幂等收藏指定番剧
     *
     * @param animeId 番剧 ID
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "收藏番剧")
    @PutMapping("/{animeId}")
    public ApiResponse<Void> addFavorite(
            @PathVariable @Positive(message = "番剧 ID 必须大于 0") Long animeId) {
        favoriteService.addFavorite(AuthContext.requireUser().accountId(), animeId);
        return ApiResponse.success();
    }

    /**
     * 幂等取消收藏指定番剧
     *
     * @param animeId 番剧 ID
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "取消收藏番剧")
    @DeleteMapping("/{animeId}")
    public ApiResponse<Void> removeFavorite(
            @PathVariable @Positive(message = "番剧 ID 必须大于 0") Long animeId) {
        favoriteService.removeFavorite(AuthContext.requireUser().accountId(), animeId);
        return ApiResponse.success();
    }

    /**
     * 分页查询当前用户的番剧收藏列表
     *
     * @param query 分页查询参数
     * @return 收藏番剧卡片分页响应
     */
    @Operation(summary = "分页查询我的收藏列表")
    @GetMapping
    public ApiResponse<PageResult<FavoriteItemVO>> pageFavorites(
            @Valid @ParameterObject @ModelAttribute PageQuery query) {
        return ApiResponse.success(
                favoriteService.pageFavorites(AuthContext.requireUser().accountId(), query));
    }
}
