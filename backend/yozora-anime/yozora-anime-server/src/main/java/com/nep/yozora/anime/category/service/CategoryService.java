package com.nep.yozora.anime.category.service;

import java.util.List;

import com.nep.yozora.anime.category.model.dto.BatchDeleteCategoriesRequest;
import com.nep.yozora.anime.category.model.dto.BatchUpdateCategoryStatusRequest;
import com.nep.yozora.anime.category.model.dto.CategoryPageQuery;
import com.nep.yozora.anime.category.model.dto.SaveCategoryRequest;
import com.nep.yozora.anime.category.model.dto.UpdateCategoryStatusRequest;
import com.nep.yozora.anime.category.model.vo.CategoryOptionVO;
import com.nep.yozora.anime.category.model.vo.CategoryVO;
import com.nep.yozora.common.core.response.PageResult;

public interface CategoryService {

    /**
     * 查询 C 端公开启用分类列表
     *
     * @return 按排序权重升序排列的分类选项列表
     */
    List<CategoryOptionVO> listPublicCategories();

    /**
     * 管理端分页查询分类列表
     *
     * @param query 分页与筛选参数
     * @return 分类分页结果
     */
    PageResult<CategoryVO> pageCategories(CategoryPageQuery query);

    /**
     * 管理端新增分类
     *
     * @param request 分类表单参数
     * @return 新建分类主键 ID 字符串
     */
    String createCategory(SaveCategoryRequest request);

    /**
     * 管理端编辑分类
     *
     * @param categoryId 分类主键 ID
     * @param request    分类表单参数
     */
    void updateCategory(Long categoryId, SaveCategoryRequest request);

    /**
     * 管理端更新单个分类启用状态
     *
     * @param categoryId 分类主键 ID
     * @param request    状态更新参数
     */
    void updateCategoryStatus(Long categoryId, UpdateCategoryStatusRequest request);

    /**
     * 管理端批量更新分类启用状态
     *
     * @param request 批量状态更新参数
     */
    void batchUpdateCategoryStatus(BatchUpdateCategoryStatusRequest request);

    /**
     * 管理端物理删除单个分类
     *
     * @param categoryId 分类主键 ID
     */
    void deleteCategory(Long categoryId);

    /**
     * 管理端批量物理删除分类
     *
     * @param request 批量删除参数
     */
    void batchDeleteCategories(BatchDeleteCategoriesRequest request);
}
