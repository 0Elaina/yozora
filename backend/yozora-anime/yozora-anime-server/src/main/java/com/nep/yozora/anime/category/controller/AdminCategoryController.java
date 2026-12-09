package com.nep.yozora.anime.category.controller;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.anime.category.model.dto.BatchDeleteCategoriesRequest;
import com.nep.yozora.anime.category.model.dto.BatchUpdateCategoryStatusRequest;
import com.nep.yozora.anime.category.model.dto.CategoryPageQuery;
import com.nep.yozora.anime.category.model.dto.SaveCategoryRequest;
import com.nep.yozora.anime.category.model.dto.UpdateCategoryStatusRequest;
import com.nep.yozora.anime.category.model.vo.CategoryVO;
import com.nep.yozora.anime.category.service.CategoryService;
import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.common.core.response.PageResult;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

/**
 * 管理端分类管理控制器
 */
@Tag(name = "分类管理接口")
@Validated
@RestController
@RequestMapping("/api/v1/admin/categories")
@RequiredArgsConstructor
public class AdminCategoryController {

    private final CategoryService categoryService;

    /**
     * 分页查询分类列表
     *
     * @param query 分类分页查询参数
     * @return 分类分页结果响应
     */
    @Operation(summary = "分页查询分类列表")
    @GetMapping
    public ApiResponse<PageResult<CategoryVO>> pageCategories(
            @Valid @ParameterObject @ModelAttribute CategoryPageQuery query) {
        // 校验管理员权限并执行分类分页查询
        AuthContext.requireAdmin();
        return ApiResponse.success(categoryService.pageCategories(query));
    }

    /**
     * 新增番剧分类
     *
     * @param request 保存分类请求参数
     * @return 新增分类 ID 响应
     */
    @Operation(summary = "新增分类")
    @PostMapping
    public ApiResponse<String> createCategory(@Valid @RequestBody SaveCategoryRequest request) {
        // 校验管理员权限并创建分类
        AuthContext.requireAdmin();
        return ApiResponse.success(categoryService.createCategory(request));
    }

    /**
     * 编辑指定分类信息
     *
     * @param categoryId 分类 ID
     * @param request    保存分类请求参数
     * @return 空成功响应
     */
    @Operation(summary = "编辑分类")
    @PutMapping("/{categoryId}")
    public ApiResponse<Void> updateCategory(
            @PathVariable @Positive(message = "分类 ID 必须大于 0") Long categoryId,
            @Valid @RequestBody SaveCategoryRequest request) {
        // 校验管理员权限并更新分类信息
        AuthContext.requireAdmin();
        categoryService.updateCategory(categoryId, request);
        return ApiResponse.success();
    }

    /**
     * 更新单个分类状态
     *
     * @param categoryId 分类 ID
     * @param request    更新分类状态请求参数
     * @return 空成功响应
     */
    @Operation(summary = "更新单个分类状态")
    @PutMapping("/{categoryId}/status")
    public ApiResponse<Void> updateCategoryStatus(
            @PathVariable @Positive(message = "分类 ID 必须大于 0") Long categoryId,
            @Valid @RequestBody UpdateCategoryStatusRequest request) {
        // 校验管理员权限并更新单个分类状态
        AuthContext.requireAdmin();
        categoryService.updateCategoryStatus(categoryId, request);
        return ApiResponse.success();
    }

    /**
     * 批量更新分类状态
     *
     * @param request 批量更新分类状态请求参数
     * @return 空成功响应
     */
    @Operation(summary = "批量更新分类状态")
    @PutMapping("/batch-status")
    public ApiResponse<Void> batchUpdateCategoryStatus(
            @Valid @RequestBody BatchUpdateCategoryStatusRequest request) {
        // 校验管理员权限并批量更新分类状态
        AuthContext.requireAdmin();
        categoryService.batchUpdateCategoryStatus(request);
        return ApiResponse.success();
    }

    /**
     * 删除单个分类
     *
     * @param categoryId 分类 ID
     * @return 空成功响应
     */
    @Operation(summary = "删除单个分类")
    @DeleteMapping("/{categoryId}")
    public ApiResponse<Void> deleteCategory(
            @PathVariable @Positive(message = "分类 ID 必须大于 0") Long categoryId) {
        // 校验管理员权限并删除指定分类
        AuthContext.requireAdmin();
        categoryService.deleteCategory(categoryId);
        return ApiResponse.success();
    }

    /**
     * 批量删除分类
     *
     * @param request 批量删除分类请求参数
     * @return 空成功响应
     */
    @Operation(summary = "批量删除分类")
    @PostMapping("/batch-delete")
    public ApiResponse<Void> batchDeleteCategories(
            @Valid @RequestBody BatchDeleteCategoriesRequest request) {
        // 校验管理员权限并批量删除分类
        AuthContext.requireAdmin();
        categoryService.batchDeleteCategories(request);
        return ApiResponse.success();
    }
}