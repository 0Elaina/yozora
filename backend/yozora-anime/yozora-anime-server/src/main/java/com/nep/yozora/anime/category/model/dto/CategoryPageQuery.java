package com.nep.yozora.anime.category.model.dto;

import com.nep.yozora.anime.category.model.enums.CategoryStatus;
import com.nep.yozora.common.core.request.PageQuery;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 管理端分类分页查询参数
 */
@Getter
@Setter
public class CategoryPageQuery extends PageQuery {

    private CategoryStatus status;

    @Size(max = 100, message = "关键词长度不能超过 100 个字符")
    private String keyword;
}
