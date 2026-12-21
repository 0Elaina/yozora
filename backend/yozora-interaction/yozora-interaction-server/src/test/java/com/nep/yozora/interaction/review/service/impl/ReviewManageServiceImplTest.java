package com.nep.yozora.interaction.review.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.OffsetDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.nep.yozora.anime.api.client.AnimeInternalClient;
import com.nep.yozora.anime.api.model.dto.AnimeInternalSummaryDTO;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.interaction.api.constants.InteractionApiCode;
import com.nep.yozora.interaction.review.mapper.AnimeReviewMapper;
import com.nep.yozora.interaction.review.model.dto.ReviewAnimeDelta;
import com.nep.yozora.interaction.review.model.dto.ReviewPageQuery;
import com.nep.yozora.interaction.review.model.entity.AnimeReview;
import com.nep.yozora.interaction.review.model.enums.ReviewStatus;
import com.nep.yozora.interaction.review.model.vo.ReviewManageItemVO;
import com.nep.yozora.interaction.stats.mapper.AnimeStatsMapper;
import com.nep.yozora.interaction.stats.model.dto.AnimeRatingDelta;
import com.nep.yozora.interaction.common.mq.InteractionEventPublisher;
import com.nep.yozora.user.api.client.UserInternalClient;
import com.nep.yozora.user.api.model.dto.UserSummaryDTO;

@ExtendWith(MockitoExtension.class)
class ReviewManageServiceImplTest {

    @Mock
    private AnimeReviewMapper animeReviewMapper;

    @Mock
    private AnimeStatsMapper animeStatsMapper;

    @Mock
    private AnimeInternalClient animeInternalClient;

    @Mock
    private UserInternalClient userInternalClient;

    @Mock
    private InteractionEventPublisher interactionEventPublisher;

    private ReviewManageServiceImpl manageService;

    @BeforeEach
    void setUp() {
        manageService = new ReviewManageServiceImpl(
                animeReviewMapper, animeStatsMapper, animeInternalClient, userInternalClient, interactionEventPublisher);
    }

    @Test
    void pageReviewsEnrichesAnimeAndUserSummaries() {
        AnimeReview review = new AnimeReview();
        review.setId(901L);
        review.setAnimeId(10L);
        review.setUserId(30L);
        review.setScore(9);
        review.setContent("好番推荐");
        review.setLikeCount(4);
        review.setStatus(ReviewStatus.NORMAL);
        review.setCreatedAt(OffsetDateTime.parse("2026-12-20T06:00:00Z"));
        review.setUpdatedAt(OffsetDateTime.parse("2026-12-20T06:00:00Z"));

        Page<AnimeReview> dbPage = new Page<>(1, 20, 1);
        dbPage.setRecords(List.of(review));
        when(animeReviewMapper.selectPage(any(), any())).thenReturn(dbPage);
        when(animeInternalClient.batchGetAnimes(any())).thenReturn(ApiResponse.success(List.of(
                AnimeInternalSummaryDTO.builder().id(10L).title("葬送的芙莉莲").build())));
        when(userInternalClient.batchGetUsers(any())).thenReturn(ApiResponse.success(List.of(
                UserSummaryDTO.builder().id(30L).username("yozora_fan").nickname("夜空旅人").build())));

        PageResult<ReviewManageItemVO> result = manageService.pageReviews(new ReviewPageQuery());

        assertThat(result.total()).isEqualTo(1);
        ReviewManageItemVO vo = result.items().getFirst();
        assertThat(vo.id()).isEqualTo("901");
        assertThat(vo.animeTitle()).isEqualTo("葬送的芙莉莲");
        assertThat(vo.username()).isEqualTo("yozora_fan");
        assertThat(vo.nickname()).isEqualTo("夜空旅人");
    }

    @Test
    void updateStatusHandlesBlockIdempotencyAndDeletedNotFound() {
        AnimeReview existing = new AnimeReview();
        existing.setId(901L);
        existing.setAnimeId(10L);
        existing.setScore(3);
        existing.setStatus(ReviewStatus.NORMAL);
        when(animeReviewMapper.selectById(901L)).thenReturn(existing);
        when(animeReviewMapper.updateStatusReturningDeltas(eq(List.of(901L)), eq(ReviewStatus.BLOCKED), any()))
                .thenReturn(List.of(createDelta(10L, 1, 1, 3L, 3L)));

        manageService.updateStatus(901L, ReviewStatus.BLOCKED);
        verify(animeStatsMapper).batchDecrementRatingStats(
                eq(List.of(new AnimeRatingDelta(10L, 1, 3L))), any(OffsetDateTime.class));

        existing.setStatus(ReviewStatus.BLOCKED);
        manageService.updateStatus(901L, ReviewStatus.BLOCKED);
        verify(animeReviewMapper, never()).updateStatusReturningDeltas(
                eq(List.of(901L)), eq(ReviewStatus.NORMAL), any());

        existing.setStatus(ReviewStatus.DELETED);
        assertThatThrownBy(() -> manageService.updateStatus(901L, ReviewStatus.NORMAL))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(InteractionApiCode.REVIEW_NOT_FOUND);
    }

    @Test
    void batchUpdateStatusRestoresAcrossAnimesInSingleBatchStatsCall() {
        when(animeReviewMapper.updateStatusReturningDeltas(eq(List.of(901L, 902L, 903L)), eq(ReviewStatus.NORMAL), any()))
                .thenReturn(List.of(
                        createDelta(10L, 2, 2, 17L, 17L),
                        createDelta(11L, 1, 1, 8L, 8L)));

        manageService.batchUpdateStatus(List.of(901L, 902L, 903L, 901L), ReviewStatus.NORMAL);

        verify(animeStatsMapper).batchIncrementRatingStats(
                eq(List.of(new AnimeRatingDelta(10L, 2, 17L), new AnimeRatingDelta(11L, 1, 8L))),
                any(OffsetDateTime.class));
    }

    @Test
    void deleteReviewDecrementsStatsOnlyForPreviouslyNormalRecords() {
        when(animeReviewMapper.softDeleteReturningDeltas(eq(List.of(901L)), any())).thenReturn(List.of());
        assertThatThrownBy(() -> manageService.deleteReview(901L))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(InteractionApiCode.REVIEW_NOT_FOUND);

        // 番剧 10 删前均已屏蔽（normalCount=0），番剧 11 与 12 存在 NORMAL 记录应单次批量扣减
        when(animeReviewMapper.softDeleteReturningDeltas(eq(List.of(901L, 902L, 903L)), any()))
                .thenReturn(List.of(
                        createDelta(10L, 2, 0, 5L, 0L),
                        createDelta(11L, 2, 1, 12L, 9L),
                        createDelta(12L, 1, 1, 7L, 7L)));

        manageService.batchDeleteReviews(List.of(901L, 902L, 903L, 901L));

        verify(animeStatsMapper).batchDecrementRatingStats(
                eq(List.of(new AnimeRatingDelta(11L, 1, 9L), new AnimeRatingDelta(12L, 1, 7L))),
                any(OffsetDateTime.class));
    }

    private ReviewAnimeDelta createDelta(
            Long animeId, int affectedCount, int normalCount, long scoreSum, long normalScoreSum) {
        ReviewAnimeDelta delta = new ReviewAnimeDelta();
        delta.setAnimeId(animeId);
        delta.setAffectedCount(affectedCount);
        delta.setNormalCount(normalCount);
        delta.setScoreSum(scoreSum);
        delta.setNormalScoreSum(normalScoreSum);
        return delta;
    }
}
