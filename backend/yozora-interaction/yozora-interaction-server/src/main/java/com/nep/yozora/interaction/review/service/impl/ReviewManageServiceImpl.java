package com.nep.yozora.interaction.review.service.impl;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.nep.yozora.anime.api.client.AnimeInternalClient;
import com.nep.yozora.anime.api.model.dto.AnimeBatchQueryRequest;
import com.nep.yozora.anime.api.model.dto.AnimeInternalSummaryDTO;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.common.core.utils.ResponseUtils;
import com.nep.yozora.common.core.utils.SqlUtils;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.mybatis.utils.PageUtils;
import com.nep.yozora.interaction.api.constants.InteractionApiCode;
import com.nep.yozora.interaction.common.mq.InteractionEventPublisher;
import com.nep.yozora.interaction.review.mapper.AnimeReviewMapper;
import com.nep.yozora.interaction.review.model.dto.ReviewAnimeDelta;
import com.nep.yozora.interaction.review.model.dto.ReviewPageQuery;
import com.nep.yozora.interaction.review.model.entity.AnimeReview;
import com.nep.yozora.interaction.review.model.enums.ReviewStatus;
import com.nep.yozora.interaction.review.model.vo.ReviewManageItemVO;
import com.nep.yozora.interaction.review.service.ReviewManageService;
import com.nep.yozora.interaction.stats.mapper.AnimeStatsMapper;
import com.nep.yozora.interaction.stats.model.dto.AnimeRatingDelta;
import com.nep.yozora.user.api.client.UserInternalClient;
import com.nep.yozora.user.api.model.dto.UserBatchQueryRequest;
import com.nep.yozora.user.api.model.dto.UserSummaryDTO;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ReviewManageServiceImpl implements ReviewManageService {

    private final AnimeReviewMapper animeReviewMapper;
    private final AnimeStatsMapper animeStatsMapper;
    private final AnimeInternalClient animeInternalClient;
    private final UserInternalClient userInternalClient;
    private final InteractionEventPublisher interactionEventPublisher;

    /**
     * 多维度分页检索未逻辑删除的番剧评价列表
     *
     * @param query 检索与分页参数
     * @return 评价治理分页结果
     */
    @Override
    public PageResult<ReviewManageItemVO> pageReviews(ReviewPageQuery query) {
        LambdaQueryWrapper<AnimeReview> wrapper = new LambdaQueryWrapper<AnimeReview>()
                .ne(AnimeReview::getStatus, ReviewStatus.DELETED)
                .eq(query.getAnimeId() != null, AnimeReview::getAnimeId, query.getAnimeId())
                .eq(query.getUserId() != null, AnimeReview::getUserId, query.getUserId())
                .eq(query.getStatus() != null, AnimeReview::getStatus, query.getStatus())
                .ge(query.getCreatedFrom() != null, AnimeReview::getCreatedAt, query.getCreatedFrom())
                .le(query.getCreatedTo() != null, AnimeReview::getCreatedAt, query.getCreatedTo())
                .orderByDesc(AnimeReview::getCreatedAt)
                .orderByDesc(AnimeReview::getId);

        if (Boolean.TRUE.equals(query.getHasContent())) {
            wrapper.isNotNull(AnimeReview::getContent);
        } else if (Boolean.FALSE.equals(query.getHasContent())) {
            wrapper.isNull(AnimeReview::getContent);
        }

        if (StringUtils.hasText(query.getKeyword())) {
            wrapper.apply(SqlUtils.likeSql("content"), SqlUtils.toContainsLikePattern(query.getKeyword()));
        }

        IPage<AnimeReview> page = animeReviewMapper.selectPage(PageUtils.toPage(query), wrapper);
        List<AnimeReview> records = page.getRecords();
        if (records == null || records.isEmpty()) {
            return new PageResult<>(List.of(), page.getTotal(), page.getCurrent(), page.getSize());
        }

        List<Long> animeIds = records.stream().map(AnimeReview::getAnimeId).distinct().toList();
        List<Long> userIds = records.stream().map(AnimeReview::getUserId).distinct().toList();

        Map<Long, AnimeInternalSummaryDTO> animeMap = ResponseUtils.getListData(
                        animeInternalClient.batchGetAnimes(new AnimeBatchQueryRequest(animeIds)))
                .stream()
                .collect(Collectors.toMap(AnimeInternalSummaryDTO::id, Function.identity(),
                        (existing, replacement) -> existing));
        Map<Long, UserSummaryDTO> userMap = ResponseUtils.getListData(
                        userInternalClient.batchGetUsers(new UserBatchQueryRequest(userIds)))
                .stream()
                .collect(Collectors.toMap(UserSummaryDTO::id, Function.identity(),
                        (existing, replacement) -> existing));

        return PageUtils.of(page, item -> ReviewManageItemVO.of(
                item,
                animeMap.get(item.getAnimeId()),
                userMap.get(item.getUserId())));
    }

    /**
     * 更新单条未逻辑删除评价的治理状态（NORMAL / BLOCKED）
     *
     * @param reviewId     评价 ID
     * @param targetStatus 目标状态
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(Long reviewId, ReviewStatus targetStatus) {
        AnimeReview existing = animeReviewMapper.selectById(reviewId);
        if (existing == null || existing.getStatus() == ReviewStatus.DELETED) {
            throw new BusinessException(InteractionApiCode.REVIEW_NOT_FOUND);
        }
        if (existing.getStatus() == targetStatus) {
            return;
        }

        OffsetDateTime now = TimeUtils.utcNow();
        List<ReviewAnimeDelta> deltas = animeReviewMapper.updateStatusReturningDeltas(
                List.of(reviewId), targetStatus, now);
        syncStatsForStatusChange(deltas, targetStatus, now);
    }

    /**
     * 批量更新未逻辑删除评价的治理状态（NORMAL / BLOCKED）
     *
     * @param reviewIds    评价 ID 列表
     * @param targetStatus 目标状态
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchUpdateStatus(List<Long> reviewIds, ReviewStatus targetStatus) {
        List<Long> distinctIds = reviewIds.stream().distinct().toList();
        OffsetDateTime now = TimeUtils.utcNow();
        List<ReviewAnimeDelta> deltas = animeReviewMapper.updateStatusReturningDeltas(distinctIds, targetStatus, now);
        syncStatsForStatusChange(deltas, targetStatus, now);
    }

    /**
     * 逻辑删除单条未删除评价
     *
     * @param reviewId 评价 ID
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteReview(Long reviewId) {
        OffsetDateTime now = TimeUtils.utcNow();
        List<ReviewAnimeDelta> deltas = animeReviewMapper.softDeleteReturningDeltas(List.of(reviewId), now);
        if (deltas.isEmpty()) {
            throw new BusinessException(InteractionApiCode.REVIEW_NOT_FOUND);
        }
        syncStatsForDeletion(deltas, now);
    }

    /**
     * 批量逻辑删除未删除评价
     *
     * @param reviewIds 评价 ID 列表
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchDeleteReviews(List<Long> reviewIds) {
        List<Long> distinctIds = reviewIds.stream().distinct().toList();
        OffsetDateTime now = TimeUtils.utcNow();
        List<ReviewAnimeDelta> deltas = animeReviewMapper.softDeleteReturningDeltas(distinctIds, now);
        syncStatsForDeletion(deltas, now);
    }

    private void syncStatsForStatusChange(
            List<ReviewAnimeDelta> deltas, ReviewStatus targetStatus, OffsetDateTime now) {
        List<AnimeRatingDelta> ratingDeltas = deltas.stream()
                .filter(delta -> delta.getAffectedCount() != null && delta.getAffectedCount() > 0)
                .map(delta -> new AnimeRatingDelta(
                        delta.getAnimeId(),
                        delta.getAffectedCount(),
                        delta.getScoreSum() != null ? delta.getScoreSum() : 0L))
                .toList();
        if (ratingDeltas.isEmpty()) {
            return;
        }
        if (targetStatus == ReviewStatus.NORMAL) {
            animeStatsMapper.batchIncrementRatingStats(ratingDeltas, now);
        } else {
            animeStatsMapper.batchDecrementRatingStats(ratingDeltas, now);
        }
        interactionEventPublisher.publishAnimeStatsChangedQuietly(
                ratingDeltas.stream().map(AnimeRatingDelta::animeId).toList());
    }

    private void syncStatsForDeletion(List<ReviewAnimeDelta> deltas, OffsetDateTime now) {
        List<AnimeRatingDelta> ratingDeltas = deltas.stream()
                .filter(delta -> delta.getNormalCount() != null && delta.getNormalCount() > 0)
                .map(delta -> new AnimeRatingDelta(
                        delta.getAnimeId(),
                        delta.getNormalCount(),
                        delta.getNormalScoreSum() != null ? delta.getNormalScoreSum() : 0L))
                .toList();
        if (!ratingDeltas.isEmpty()) {
            animeStatsMapper.batchDecrementRatingStats(ratingDeltas, now);
            interactionEventPublisher.publishAnimeStatsChangedQuietly(
                    ratingDeltas.stream().map(AnimeRatingDelta::animeId).toList());
        }
    }
}
