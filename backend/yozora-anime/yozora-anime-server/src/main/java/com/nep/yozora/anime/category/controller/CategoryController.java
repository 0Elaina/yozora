package com.nep.yozora.anime.category.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.anime.category.model.vo.CategoryOptionVO;
import com.nep.yozora.anime.category.service.CategoryService;
import com.nep.yozora.common.core.response.ApiResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@Tag(name = "分类公开接口")
@RestController
@RequestMapping("/api/v1/categories")
@RequiredArgsConstructor
public class CategoryController {

    private final CategoryService categoryService;

    /**
     * 查询公开可用的启用分类列表
     *
     * @return 分类选项列表响应
     */
    @Operation(summary = "查询启用分类列表")
    @GetMapping
    public ApiResponse<List<CategoryOptionVO>> listPublicCategories() {
        // 查询启用状态的公开分类列表并封装返回
        return ApiResponse.success(categoryService.listPublicCategories());
    }
}