package com.nep.yozora.interaction.review.service;

import java.util.List;

import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.interaction.review.model.dto.ReviewPageQuery;
import com.nep.yozora.interaction.review.model.enums.ReviewStatus;
import com.nep.yozora.interaction.review.model.vo.ReviewManageItemVO;

public interface ReviewManageService {

    /**
     * 多维度分页检索未逻辑删除的番剧评价列表
     *
     * @param query 检索与分页参数
     * @return 评价治理分页结果
     */
    PageResult<ReviewManageItemVO> pageReviews(ReviewPageQuery query);

    /**
     * 更新单条未逻辑删除评价的治理状态（NORMAL / BLOCKED）
     *
     * @param reviewId     评价 ID
     * @param targetStatus 目标状态
     */
    void updateStatus(Long reviewId, ReviewStatus targetStatus);

    /**
     * 批量更新未逻辑删除评价的治理状态（NORMAL / BLOCKED）
     *
     * @param reviewIds    评价 ID 列表
     * @param targetStatus 目标状态
     */
    void batchUpdateStatus(List<Long> reviewIds, ReviewStatus targetStatus);

    /**
     * 逻辑删除单条未删除评价
     *
     * @param reviewId 评价 ID
     */
    void deleteReview(Long reviewId);

    /**
     * 批量逻辑删除未删除评价
     *
     * @param reviewIds 评价 ID 列表
     */
    void batchDeleteReviews(List<Long> reviewIds);
}
