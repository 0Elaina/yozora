package com.nep.yozora.anime.tag.model.dto;

import com.nep.yozora.anime.tag.model.enums.TagStatus;
import com.nep.yozora.common.core.request.PageQuery;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 管理端标签分页查询参数
 */
@Getter
@Setter
public class TagPageQuery extends PageQuery {

    private TagStatus status;

    private Boolean featured;

    @Size(max = 100, message = "关键词长度不能超过 100 个字符")
    private String keyword;
}
