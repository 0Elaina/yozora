package com.nep.yozora.interaction.overview.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.nep.yozora.interaction.favorite.mapper.UserFavoriteMapper;
import com.nep.yozora.interaction.overview.model.vo.AnimeInteractionOverviewVO;
import com.nep.yozora.interaction.review.mapper.AnimeReviewMapper;
import com.nep.yozora.interaction.review.model.entity.AnimeReview;
import com.nep.yozora.interaction.review.model.enums.ReviewStatus;
import com.nep.yozora.interaction.stats.mapper.AnimeStatsMapper;
import com.nep.yozora.interaction.stats.model.entity.AnimeStats;
import com.nep.yozora.interaction.watch.mapper.WatchHistoryMapper;

@ExtendWith(MockitoExtension.class)
class AnimeOverviewServiceImplTest {

    @Mock
    private AnimeStatsMapper animeStatsMapper;

    @Mock
    private UserFavoriteMapper userFavoriteMapper;

    @Mock
    private WatchHistoryMapper watchHistoryMapper;

    @Mock
    private AnimeReviewMapper animeReviewMapper;

    private AnimeOverviewServiceImpl overviewService;

    @BeforeEach
    void setUp() {
        overviewService = new AnimeOverviewServiceImpl(
                animeStatsMapper, userFavoriteMapper, watchHistoryMapper, animeReviewMapper);
    }

    @Test
    void getAnimeOverviewReturnsStatsAndMyReview() {
        AnimeStats stats = new AnimeStats();
        stats.setAnimeId(10L);
        stats.setFavoriteCount(12);
        stats.setDanmakuCount(45);
        stats.setRatingCount(3);
        stats.setRatingSum(28L);
        stats.setCommentCount(18);
        when(animeStatsMapper.selectById(10L)).thenReturn(stats);
        when(userFavoriteMapper.exists(any())).thenReturn(true);
        when(watchHistoryMapper.selectOne(any())).thenReturn(null);

        AnimeReview review = new AnimeReview();
        review.setId(801L);
        review.setAnimeId(10L);
        review.setUserId(1001L);
        review.setScore(9);
        review.setContent("非常好看");
        review.setLikeCount(5);
        review.setStatus(ReviewStatus.NORMAL);
        review.setCreatedAt(OffsetDateTime.parse("2026-12-20T06:00:00Z"));
        review.setUpdatedAt(OffsetDateTime.parse("2026-12-20T06:00:00Z"));
        when(animeReviewMapper.selectOne(any())).thenReturn(review);

        AnimeInteractionOverviewVO overview = overviewService.getAnimeOverview(10L, 1001L);

        assertThat(overview.animeId()).isEqualTo("10");
        assertThat(overview.favoriteCount()).isEqualTo(12);
        assertThat(overview.danmakuCount()).isEqualTo(45);
        assertThat(overview.ratingCount()).isEqualTo(3);
        assertThat(overview.averageScore()).isEqualByComparingTo(new BigDecimal("9.3"));
        assertThat(overview.commentCount()).isEqualTo(18);
        assertThat(overview.favorited()).isTrue();
        assertThat(overview.lastWatched()).isNull();
        assertThat(overview.myReview()).isNotNull();
        assertThat(overview.myReview().id()).isEqualTo("801");
        assertThat(overview.myReview().score()).isEqualTo(9);
        assertThat(overview.myReview().status()).isEqualTo(ReviewStatus.NORMAL);
    }

    @Test
    void getAnimeOverviewDefaultsCountsToZeroWhenStatsMissing() {
        when(animeStatsMapper.selectById(10L)).thenReturn(null);

        AnimeInteractionOverviewVO overview = overviewService.getAnimeOverview(10L, null);

        assertThat(overview.favoriteCount()).isZero();
        assertThat(overview.danmakuCount()).isZero();
        assertThat(overview.ratingCount()).isZero();
        assertThat(overview.averageScore()).isNull();
        assertThat(overview.commentCount()).isZero();
        assertThat(overview.favorited()).isNull();
        assertThat(overview.lastWatched()).isNull();
        assertThat(overview.myReview()).isNull();
    }
}
