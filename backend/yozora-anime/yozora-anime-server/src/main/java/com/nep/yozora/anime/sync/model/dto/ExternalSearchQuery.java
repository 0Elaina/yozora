package com.nep.yozora.anime.sync.model.dto;

import com.nep.yozora.anime.sync.model.enums.ExternalSource;
import com.nep.yozora.common.core.request.PageQuery;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 外部数据源番剧搜索参数
 */
@Getter
@Setter
public class ExternalSearchQuery extends PageQuery {

    private ExternalSource source = ExternalSource.BANGUMI;

    @NotBlank(message = "搜索关键词不能为空")
    @Size(max = 100, message = "搜索关键词不能超过 100 个字符")
    private String keyword;

    public ExternalSource resolvedSource() {
        return source != null ? source : ExternalSource.BANGUMI;
    }
}
