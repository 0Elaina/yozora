package com.nep.yozora.interaction.review.model.dto;

import com.nep.yozora.common.core.request.PageQuery;
import com.nep.yozora.interaction.review.model.enums.ReviewSort;

import lombok.Getter;
import lombok.Setter;

/**
 * 番剧公开短评分页查询参数
 */
@Getter
@Setter
public class PublicReviewPageQuery extends PageQuery {

    private ReviewSort sort = ReviewSort.HOT;

    public ReviewSort resolveSort() {
        return sort != null ? sort : ReviewSort.HOT;
    }
}
