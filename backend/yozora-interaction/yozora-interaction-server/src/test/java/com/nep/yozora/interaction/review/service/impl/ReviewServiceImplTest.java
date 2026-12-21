package com.nep.yozora.interaction.review.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.OffsetDateTime;
import java.util.List;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.nep.yozora.anime.api.client.AnimeInternalClient;
import com.nep.yozora.anime.api.model.dto.AnimeInternalSummaryDTO;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.interaction.api.constants.InteractionApiCode;
import com.nep.yozora.interaction.common.mq.InteractionEventPublisher;
import com.nep.yozora.interaction.like.mapper.ContentLikeMapper;
import com.nep.yozora.interaction.like.model.enums.LikeTargetType;
import com.nep.yozora.interaction.review.mapper.AnimeReviewMapper;
import com.nep.yozora.interaction.review.model.dto.PublicReviewPageQuery;
import com.nep.yozora.interaction.review.model.dto.SaveReviewRequest;
import com.nep.yozora.interaction.review.model.entity.AnimeReview;
import com.nep.yozora.interaction.review.model.enums.ReviewStatus;
import com.nep.yozora.interaction.review.model.vo.MyReviewSummaryVO;
import com.nep.yozora.interaction.review.model.vo.ReviewVO;
import com.nep.yozora.interaction.stats.mapper.AnimeStatsMapper;
import com.nep.yozora.user.api.client.UserInternalClient;
import com.nep.yozora.user.api.model.dto.UserSummaryDTO;

@ExtendWith(MockitoExtension.class)
class ReviewServiceImplTest {

    @Mock
    private AnimeReviewMapper animeReviewMapper;

    @Mock
    private ContentLikeMapper contentLikeMapper;

    @Mock
    private AnimeStatsMapper animeStatsMapper;

    @Mock
    private AnimeInternalClient animeInternalClient;

    @Mock
    private UserInternalClient userInternalClient;

    @Mock
    private TransactionTemplate transactionTemplate;

    @Mock
    private InteractionEventPublisher interactionEventPublisher;

    private ReviewServiceImpl reviewService;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), AnimeReview.class);
    }

    @BeforeEach
    void setUp() {
        reviewService = new ReviewServiceImpl(
                animeReviewMapper,
                contentLikeMapper,
                animeStatsMapper,
                animeInternalClient,
                userInternalClient,
                transactionTemplate,
                interactionEventPublisher);
    }

    @Test
    void saveReviewCreatesNewReviewAndIncrementsRatingStats() {
        stubAvailableAnime(10L);
        stubTransactionExecute();
        when(animeReviewMapper.selectActiveForUpdate(1001L, 10L)).thenReturn(null);
        when(animeReviewMapper.insert(any(AnimeReview.class))).thenAnswer(invocation -> {
            AnimeReview target = invocation.getArgument(0);
            target.setId(8001L);
            target.setCreatedAt(OffsetDateTime.parse("2026-12-20T06:00:00Z"));
            target.setUpdatedAt(OffsetDateTime.parse("2026-12-20T06:00:00Z"));
            return 1;
        });

        MyReviewSummaryVO result = reviewService.saveReview(1001L, 10L, new SaveReviewRequest(9, "封神之作"));

        ArgumentCaptor<AnimeReview> captor = ArgumentCaptor.forClass(AnimeReview.class);
        verify(animeReviewMapper).insert(captor.capture());
        assertThat(captor.getValue().getScore()).isEqualTo(9);
        assertThat(captor.getValue().getContent()).isEqualTo("封神之作");
        assertThat(captor.getValue().getStatus()).isEqualTo(ReviewStatus.NORMAL);
        verify(animeStatsMapper).incrementRatingStats(eq(10L), eq(9), any(OffsetDateTime.class));
        assertThat(result.id()).isEqualTo("8001");
        assertThat(result.score()).isEqualTo(9);
    }

    @Test
    void saveReviewUpdatesExistingNormalReviewAndAdjustsScoreSumDelta() {
        stubAvailableAnime(10L);
        stubTransactionExecute();
        AnimeReview existing = createReview(8001L, 10L, 1001L, 7, "旧短评", ReviewStatus.NORMAL);
        when(animeReviewMapper.selectActiveForUpdate(1001L, 10L)).thenReturn(existing);

        MyReviewSummaryVO result = reviewService.saveReview(1001L, 10L, new SaveReviewRequest(10, "   "));

        verify(animeReviewMapper).update(isNull(), any());
        verify(animeStatsMapper).adjustRatingScoreSum(eq(10L), eq(3), any(OffsetDateTime.class));
        assertThat(result.score()).isEqualTo(10);
        assertThat(result.content()).isNull();
    }

    @Test
    void saveReviewRejectsBlockedReviewAndUnavailableAnime() {
        when(animeInternalClient.getAnime(10L)).thenReturn(ApiResponse.success(
                AnimeInternalSummaryDTO.builder().id(10L).available(false).build()));
        assertThatThrownBy(() -> reviewService.saveReview(1001L, 10L, new SaveReviewRequest(8, "不错")))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(InteractionApiCode.REVIEW_ANIME_UNAVAILABLE);

        stubAvailableAnime(10L);
        stubTransactionExecute();
        AnimeReview blocked = createReview(8001L, 10L, 1001L, 2, "违规短评", ReviewStatus.BLOCKED);
        when(animeReviewMapper.selectActiveForUpdate(1001L, 10L)).thenReturn(blocked);
        assertThatThrownBy(() -> reviewService.saveReview(1001L, 10L, new SaveReviewRequest(8, "改一下")))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(InteractionApiCode.REVIEW_BLOCKED_RESTRICTED);
    }

    @Test
    void deleteOwnReviewHandlesNormalBlockedAndOtherUser() {
        AnimeReview normal = createReview(8001L, 10L, 1001L, 8, "好看", ReviewStatus.NORMAL);
        when(animeReviewMapper.selectByIdForUpdate(8001L)).thenReturn(normal);
        when(animeReviewMapper.update(isNull(), any())).thenReturn(1);
        reviewService.deleteOwnReview(1001L, 8001L);
        verify(animeStatsMapper).decrementRatingStats(eq(10L), eq(8), any(OffsetDateTime.class));

        AnimeReview blocked = createReview(8002L, 10L, 1001L, 2, "违规", ReviewStatus.BLOCKED);
        when(animeReviewMapper.selectByIdForUpdate(8002L)).thenReturn(blocked);
        assertThatThrownBy(() -> reviewService.deleteOwnReview(1001L, 8002L))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(InteractionApiCode.REVIEW_BLOCKED_RESTRICTED);

        AnimeReview others = createReview(8003L, 10L, 2002L, 9, "别人的", ReviewStatus.NORMAL);
        when(animeReviewMapper.selectByIdForUpdate(8003L)).thenReturn(others);
        assertThatThrownBy(() -> reviewService.deleteOwnReview(1001L, 8003L))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(ApiCode.FORBIDDEN);
    }

    @Test
    void pageAnimeReviewsEnrichesAuthorAndBatchLikedState() {
        AnimeReview first = createReview(8001L, 10L, 1001L, 9, "短评一", ReviewStatus.NORMAL);
        AnimeReview second = createReview(8002L, 10L, 1002L, 8, "短评二", ReviewStatus.NORMAL);
        Page<AnimeReview> dbPage = new Page<>(1, 20, 2);
        dbPage.setRecords(List.of(first, second));
        when(animeReviewMapper.selectPage(any(), any())).thenReturn(dbPage);
        when(userInternalClient.batchGetUsers(any())).thenReturn(ApiResponse.success(List.of(
                UserSummaryDTO.builder().id(1001L).nickname("旅人A").avatarUrl("https://a.png").build(),
                UserSummaryDTO.builder().id(1002L).nickname("旅人B").avatarUrl("https://b.png").build())));
        when(contentLikeMapper.selectLikedTargetIds(1001L, LikeTargetType.REVIEW, List.of(8001L, 8002L)))
                .thenReturn(List.of(8002L));

        PageResult<ReviewVO> result = reviewService.pageAnimeReviews(10L, new PublicReviewPageQuery(), 1001L);

        assertThat(result.items()).hasSize(2);
        assertThat(result.items()).extracting(ReviewVO::authorNickname).containsExactly("旅人A", "旅人B");
        assertThat(result.items()).extracting(ReviewVO::liked).containsExactly(false, true);
        assertThat(result.items()).extracting(ReviewVO::mine).containsExactly(true, false);
    }

    @Test
    void likeAndUnlikeReviewEnforceVisibilityAndIdempotency() {
        AnimeReview ratingOnly = createReview(8001L, 10L, 1002L, 9, null, ReviewStatus.NORMAL);
        when(animeReviewMapper.selectById(8001L)).thenReturn(ratingOnly);
        assertThatThrownBy(() -> reviewService.likeReview(1001L, 8001L))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(InteractionApiCode.REVIEW_LIKE_UNAVAILABLE);

        AnimeReview normal = createReview(8002L, 10L, 1002L, 9, "好番", ReviewStatus.NORMAL);
        when(animeReviewMapper.selectById(8002L)).thenReturn(normal);
        when(contentLikeMapper.insertIgnore(eq(1001L), eq(LikeTargetType.REVIEW), eq(8002L), any()))
                .thenReturn(1, 0);
        reviewService.likeReview(1001L, 8002L);
        reviewService.likeReview(1001L, 8002L);
        verify(animeReviewMapper).incrementLikeCount(8002L);

        when(contentLikeMapper.deleteLike(1001L, LikeTargetType.REVIEW, 8002L)).thenReturn(1, 0);
        reviewService.unlikeReview(1001L, 8002L);
        reviewService.unlikeReview(1001L, 8002L);
        verify(animeReviewMapper).decrementLikeCount(8002L);
        verify(animeReviewMapper, never()).incrementLikeCount(8001L);
    }

    private void stubAvailableAnime(Long animeId) {
        when(animeInternalClient.getAnime(animeId)).thenReturn(ApiResponse.success(
                AnimeInternalSummaryDTO.builder().id(animeId).title("葬送的芙莉莲").available(true).build()));
    }

    @SuppressWarnings("unchecked")
    private void stubTransactionExecute() {
        when(transactionTemplate.execute(any())).thenAnswer(invocation -> {
            TransactionCallback<MyReviewSummaryVO> callback = invocation.getArgument(0);
            return callback.doInTransaction(null);
        });
    }

    private AnimeReview createReview(
            Long id, Long animeId, Long userId, int score, String content, ReviewStatus status) {
        AnimeReview review = new AnimeReview();
        review.setId(id);
        review.setAnimeId(animeId);
        review.setUserId(userId);
        review.setScore(score);
        review.setContent(content);
        review.setLikeCount(0);
        review.setStatus(status);
        review.setCreatedAt(OffsetDateTime.parse("2026-12-20T06:00:00Z"));
        review.setUpdatedAt(OffsetDateTime.parse("2026-12-20T06:00:00Z"));
        return review;
    }
}
