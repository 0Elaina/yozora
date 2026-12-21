package com.nep.yozora.search.anime.model.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * C 端番剧搜索联想查询参数
 */
@Getter
@Setter
public class AnimeSuggestQuery {

    @NotBlank(message = "联想关键词不能为空")
    @Size(max = 60, message = "联想关键词长度不能超过 60 字符")
    private String keyword;

    @Min(value = 1, message = "联想条数不能小于 1")
    @Max(value = 20, message = "联想条数不能超过 20")
    private Integer limit = 8;

    public int resolvedLimit() {
        return limit != null ? limit : 8;
    }
}
