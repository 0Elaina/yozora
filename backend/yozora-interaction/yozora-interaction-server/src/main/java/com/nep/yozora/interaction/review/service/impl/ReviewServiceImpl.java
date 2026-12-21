package com.nep.yozora.interaction.review.service.impl;

import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.nep.yozora.anime.api.client.AnimeInternalClient;
import com.nep.yozora.anime.api.model.dto.AnimeBatchQueryRequest;
import com.nep.yozora.anime.api.model.dto.AnimeInternalSummaryDTO;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.request.PageQuery;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.common.core.utils.ResponseUtils;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.mybatis.utils.PageUtils;
import com.nep.yozora.interaction.api.constants.InteractionApiCode;
import com.nep.yozora.interaction.common.mq.InteractionEventPublisher;
import com.nep.yozora.interaction.like.mapper.ContentLikeMapper;
import com.nep.yozora.interaction.like.model.enums.LikeTargetType;
import com.nep.yozora.interaction.review.mapper.AnimeReviewMapper;
import com.nep.yozora.interaction.review.model.dto.PublicReviewPageQuery;
import com.nep.yozora.interaction.review.model.dto.SaveReviewRequest;
import com.nep.yozora.interaction.review.model.entity.AnimeReview;
import com.nep.yozora.interaction.review.model.enums.ReviewStatus;
import com.nep.yozora.interaction.review.model.vo.MyReviewItemVO;
import com.nep.yozora.interaction.review.model.vo.MyReviewSummaryVO;
import com.nep.yozora.interaction.review.model.vo.ReviewVO;
import com.nep.yozora.interaction.review.service.ReviewService;
import com.nep.yozora.interaction.stats.mapper.AnimeStatsMapper;
import com.nep.yozora.user.api.client.UserInternalClient;
import com.nep.yozora.user.api.model.dto.UserBatchQueryRequest;
import com.nep.yozora.user.api.model.dto.UserSummaryDTO;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ReviewServiceImpl implements ReviewService {

    private final AnimeReviewMapper animeReviewMapper;
    private final ContentLikeMapper contentLikeMapper;
    private final AnimeStatsMapper animeStatsMapper;
    private final AnimeInternalClient animeInternalClient;
    private final UserInternalClient userInternalClient;
    private final TransactionTemplate transactionTemplate;
    private final InteractionEventPublisher interactionEventPublisher;

    /**
     * 普通用户幂等发表或修改指定已上架番剧的个人评分与短评
     *
     * @param userId  用户 ID
     * @param animeId 番剧 ID
     * @param request 评分与短评请求参数
     * @return 最新个人评价摘要视图
     */
    @Override
    public MyReviewSummaryVO saveReview(Long userId, Long animeId, SaveReviewRequest request) {
        // 事务外校验目标番剧存在且处于已上架状态
        ApiResponse<AnimeInternalSummaryDTO> response = animeInternalClient.getAnime(animeId);
        AnimeInternalSummaryDTO anime = response != null ? response.data() : null;
        if (anime == null || !anime.available()) {
            throw new BusinessException(InteractionApiCode.REVIEW_ANIME_UNAVAILABLE);
        }

        // 本地短事务内锁定本人已有评价并执行更新或新建，同时维护番剧评分聚合统计
        OffsetDateTime now = TimeUtils.utcNow();
        try {
            return transactionTemplate.execute(status -> {
                AnimeReview existing = animeReviewMapper.selectActiveForUpdate(userId, animeId);
                if (existing != null) {
                    if (existing.getStatus() == ReviewStatus.BLOCKED) {
                        throw new BusinessException(InteractionApiCode.REVIEW_BLOCKED_RESTRICTED);
                    }
                    int scoreDelta = request.score() - existing.getScore();
                    animeReviewMapper.update(null, new LambdaUpdateWrapper<AnimeReview>()
                            .set(AnimeReview::getScore, request.score())
                            .set(AnimeReview::getContent, request.content())
                            .set(AnimeReview::getUpdatedAt, now)
                            .eq(AnimeReview::getId, existing.getId()));
                    if (scoreDelta != 0) {
                        animeStatsMapper.adjustRatingScoreSum(animeId, scoreDelta, now);
                        interactionEventPublisher.publishAnimeStatsChangedQuietly(animeId);
                    }
                    existing.setScore(request.score());
                    existing.setContent(request.content());
                    existing.setUpdatedAt(now);
                    return MyReviewSummaryVO.of(existing);
                }

                AnimeReview review = new AnimeReview();
                review.setAnimeId(animeId);
                review.setUserId(userId);
                review.setScore(request.score());
                review.setContent(request.content());
                review.setLikeCount(0);
                review.setStatus(ReviewStatus.NORMAL);
                animeReviewMapper.insert(review);
                animeStatsMapper.incrementRatingStats(animeId, request.score(), now);
                interactionEventPublisher.publishAnimeStatsChangedQuietly(animeId);
                return MyReviewSummaryVO.of(review);
            });
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(ApiCode.CONFLICT, "请勿重复提交评价");
        }
    }

    /**
     * 普通用户逻辑删除本人处于 NORMAL 状态的评价
     *
     * @param userId   用户 ID
     * @param reviewId 评价 ID
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteOwnReview(Long userId, Long reviewId) {
        // 事务内按主键锁定评价行，避免并发修改评分时按旧分值扣减导致统计漂移
        AnimeReview review = animeReviewMapper.selectByIdForUpdate(reviewId);
        if (review == null || review.getStatus() == ReviewStatus.DELETED) {
            throw new BusinessException(InteractionApiCode.REVIEW_NOT_FOUND);
        }
        if (!userId.equals(review.getUserId())) {
            throw new BusinessException(ApiCode.FORBIDDEN, "无权删除他人发表的评价");
        }
        if (review.getStatus() == ReviewStatus.BLOCKED) {
            throw new BusinessException(InteractionApiCode.REVIEW_BLOCKED_RESTRICTED);
        }

        // 持有行锁后更新状态并按锁定记录的实际分值扣减番剧评分统计
        OffsetDateTime now = TimeUtils.utcNow();
        animeReviewMapper.update(null, new LambdaUpdateWrapper<AnimeReview>()
                .set(AnimeReview::getStatus, ReviewStatus.DELETED)
                .set(AnimeReview::getUpdatedAt, now)
                .eq(AnimeReview::getId, reviewId));
        animeStatsMapper.decrementRatingStats(review.getAnimeId(), review.getScore(), now);
        interactionEventPublisher.publishAnimeStatsChangedQuietly(review.getAnimeId());
    }

    /**
     * 公开分页查询指定番剧的正常有正文短评列表
     *
     * @param animeId       番剧 ID
     * @param query         分页与排序参数
     * @param currentUserId 当前普通用户 ID，未登录或非普通用户时为 null
     * @return 短评分页结果
     */
    @Override
    public PageResult<ReviewVO> pageAnimeReviews(Long animeId, PublicReviewPageQuery query, Long currentUserId) {
        LambdaQueryWrapper<AnimeReview> wrapper = new LambdaQueryWrapper<AnimeReview>()
                .eq(AnimeReview::getAnimeId, animeId)
                .eq(AnimeReview::getStatus, ReviewStatus.NORMAL)
                .isNotNull(AnimeReview::getContent);

        switch (query.resolveSort()) {
            case HOT -> wrapper.orderByDesc(AnimeReview::getLikeCount)
                    .orderByDesc(AnimeReview::getCreatedAt)
                    .orderByDesc(AnimeReview::getId);
            case LATEST -> wrapper.orderByDesc(AnimeReview::getCreatedAt)
                    .orderByDesc(AnimeReview::getId);
            case SCORE_DESC -> wrapper.orderByDesc(AnimeReview::getScore)
                    .orderByDesc(AnimeReview::getCreatedAt)
                    .orderByDesc(AnimeReview::getId);
            case SCORE_ASC -> wrapper.orderByAsc(AnimeReview::getScore)
                    .orderByDesc(AnimeReview::getCreatedAt)
                    .orderByDesc(AnimeReview::getId);
        }

        IPage<AnimeReview> page = animeReviewMapper.selectPage(PageUtils.toPage(query), wrapper);
        List<AnimeReview> records = page.getRecords();
        if (records == null || records.isEmpty()) {
            return new PageResult<>(List.of(), page.getTotal(), page.getCurrent(), page.getSize());
        }

        // 批量回填作者昵称头像，登录态下一次性批量回查当前页点赞态
        List<Long> userIds = records.stream().map(AnimeReview::getUserId).distinct().toList();
        Map<Long, UserSummaryDTO> userMap = ResponseUtils.getListData(
                        userInternalClient.batchGetUsers(new UserBatchQueryRequest(userIds)))
                .stream()
                .collect(Collectors.toMap(UserSummaryDTO::id, Function.identity(),
                        (existing, replacement) -> existing));

        Set<Long> likedIds = currentUserId == null
                ? Set.of()
                : new HashSet<>(contentLikeMapper.selectLikedTargetIds(
                        currentUserId,
                        LikeTargetType.REVIEW,
                        records.stream().map(AnimeReview::getId).toList()));

        return PageUtils.of(page, item -> ReviewVO.of(
                item,
                userMap.get(item.getUserId()),
                likedIds.contains(item.getId()),
                currentUserId));
    }

    /**
     * 普通用户分页查看本人全部未删除评价（含仅打分与已屏蔽记录）
     *
     * @param userId 用户 ID
     * @param query  分页参数
     * @return 我的评价分页结果
     */
    @Override
    public PageResult<MyReviewItemVO> pageMyReviews(Long userId, PageQuery query) {
        IPage<AnimeReview> page = animeReviewMapper.selectPage(
                PageUtils.toPage(query),
                new LambdaQueryWrapper<AnimeReview>()
                        .eq(AnimeReview::getUserId, userId)
                        .ne(AnimeReview::getStatus, ReviewStatus.DELETED)
                        .orderByDesc(AnimeReview::getUpdatedAt)
                        .orderByDesc(AnimeReview::getId));

        List<AnimeReview> records = page.getRecords();
        if (records == null || records.isEmpty()) {
            return new PageResult<>(List.of(), page.getTotal(), page.getCurrent(), page.getSize());
        }

        List<Long> animeIds = records.stream().map(AnimeReview::getAnimeId).distinct().toList();
        Map<Long, AnimeInternalSummaryDTO> animeMap = ResponseUtils.getListData(
                        animeInternalClient.batchGetAnimes(new AnimeBatchQueryRequest(animeIds)))
                .stream()
                .collect(Collectors.toMap(AnimeInternalSummaryDTO::id, Function.identity(),
                        (existing, replacement) -> existing));

        return PageUtils.of(page, item -> MyReviewItemVO.of(item, animeMap.get(item.getAnimeId())));
    }

    /**
     * 普通用户幂等点赞指定正常有正文短评
     *
     * @param userId   用户 ID
     * @param reviewId 评价 ID
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void likeReview(Long userId, Long reviewId) {
        AnimeReview review = animeReviewMapper.selectById(reviewId);
        if (review == null || review.getStatus() == ReviewStatus.DELETED) {
            throw new BusinessException(InteractionApiCode.REVIEW_NOT_FOUND);
        }
        if (review.getStatus() != ReviewStatus.NORMAL || !StringUtils.hasText(review.getContent())) {
            throw new BusinessException(InteractionApiCode.REVIEW_LIKE_UNAVAILABLE);
        }

        int inserted = contentLikeMapper.insertIgnore(userId, LikeTargetType.REVIEW, reviewId, TimeUtils.utcNow());
        if (inserted > 0) {
            animeReviewMapper.incrementLikeCount(reviewId);
        }
    }

    /**
     * 普通用户幂等取消点赞指定评价
     *
     * @param userId   用户 ID
     * @param reviewId 评价 ID
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void unlikeReview(Long userId, Long reviewId) {
        // 不校验评价当前状态，确保已屏蔽或已删除评价仍可幂等取消点赞
        int deleted = contentLikeMapper.deleteLike(userId, LikeTargetType.REVIEW, reviewId);
        if (deleted > 0) {
            animeReviewMapper.decrementLikeCount(reviewId);
        }
    }
}
