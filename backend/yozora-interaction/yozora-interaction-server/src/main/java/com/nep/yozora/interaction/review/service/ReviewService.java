package com.nep.yozora.interaction.review.service;

import com.nep.yozora.common.core.request.PageQuery;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.interaction.review.model.dto.PublicReviewPageQuery;
import com.nep.yozora.interaction.review.model.dto.SaveReviewRequest;
import com.nep.yozora.interaction.review.model.vo.MyReviewItemVO;
import com.nep.yozora.interaction.review.model.vo.MyReviewSummaryVO;
import com.nep.yozora.interaction.review.model.vo.ReviewVO;

public interface ReviewService {

    /**
     * 普通用户幂等发表或修改指定已上架番剧的个人评分与短评
     *
     * @param userId  用户 ID
     * @param animeId 番剧 ID
     * @param request 评分与短评请求参数
     * @return 最新个人评价摘要视图
     */
    MyReviewSummaryVO saveReview(Long userId, Long animeId, SaveReviewRequest request);

    /**
     * 普通用户逻辑删除本人处于 NORMAL 状态的评价
     *
     * @param userId   用户 ID
     * @param reviewId 评价 ID
     */
    void deleteOwnReview(Long userId, Long reviewId);

    /**
     * 公开分页查询指定番剧的正常有正文短评列表
     *
     * @param animeId       番剧 ID
     * @param query         分页与排序参数
     * @param currentUserId 当前普通用户 ID，未登录或非普通用户时为 null
     * @return 短评分页结果
     */
    PageResult<ReviewVO> pageAnimeReviews(Long animeId, PublicReviewPageQuery query, Long currentUserId);

    /**
     * 普通用户分页查看本人全部未删除评价（含仅打分与已屏蔽记录）
     *
     * @param userId 用户 ID
     * @param query  分页参数
     * @return 我的评价分页结果
     */
    PageResult<MyReviewItemVO> pageMyReviews(Long userId, PageQuery query);

    /**
     * 普通用户幂等点赞指定正常有正文短评
     *
     * @param userId   用户 ID
     * @param reviewId 评价 ID
     */
    void likeReview(Long userId, Long reviewId);

    /**
     * 普通用户幂等取消点赞指定评价
     *
     * @param userId   用户 ID
     * @param reviewId 评价 ID
     */
    void unlikeReview(Long userId, Long reviewId);
}
