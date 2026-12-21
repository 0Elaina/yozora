package com.nep.yozora.search.ranking.model.vo;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import com.nep.yozora.search.common.model.doc.AnimeCardEsDoc;
import com.nep.yozora.search.common.model.vo.AnimeCardCategoryVO;
import com.nep.yozora.search.common.model.vo.AnimeCardTagVO;

import lombok.Builder;

/**
 * C 端番剧排行榜单条卡片视图（复用搜索卡片同口径元数据与互动统计）
 */
@Builder
public record AnimeRankingItemVO(
        int rank,
        String id,
        String title,
        String originalTitle,
        String coverUrl,
        AnimeCardCategoryVO category,
        List<AnimeCardTagVO> tags,
        String region,
        Integer releaseYear,
        String releaseSeason,
        String broadcastWeekday,
        Integer totalEpisodes,
        Integer publishedEpisodeCount,
        String broadcastStatus,
        int favoriteCount,
        int danmakuCount,
        int ratingCount,
        BigDecimal averageScore,
        int commentCount,
        double hotScore) {

    public static AnimeRankingItemVO of(int rank, AnimeCardEsDoc doc, String coverUrl) {
        List<AnimeCardTagVO> tagVos = doc.tags() == null
                ? List.of()
                : doc.tags().stream().map(AnimeCardTagVO::of).toList();
        int ratingCount = doc.resolvedRatingCount();
        BigDecimal averageScore = ratingCount > 0
                ? BigDecimal.valueOf(doc.resolvedAverageScore()).setScale(1, RoundingMode.HALF_UP)
                : null;
        return AnimeRankingItemVO.builder()
                .rank(rank)
                .id(doc.id() != null ? String.valueOf(doc.id()) : null)
                .title(doc.title())
                .originalTitle(doc.originalTitle())
                .coverUrl(coverUrl)
                .category(AnimeCardCategoryVO.of(doc.category()))
                .tags(tagVos)
                .region(doc.region())
                .releaseYear(doc.releaseYear())
                .releaseSeason(doc.releaseSeason())
                .broadcastWeekday(doc.broadcastWeekday())
                .totalEpisodes(doc.totalEpisodes())
                .publishedEpisodeCount(doc.publishedEpisodeCount() != null ? doc.publishedEpisodeCount() : 0)
                .broadcastStatus(doc.broadcastStatus())
                .favoriteCount(doc.resolvedFavoriteCount())
                .danmakuCount(doc.resolvedDanmakuCount())
                .ratingCount(ratingCount)
                .averageScore(averageScore)
                .commentCount(doc.resolvedCommentCount())
                .hotScore(doc.resolvedHotScore())
                .build();
    }
}
