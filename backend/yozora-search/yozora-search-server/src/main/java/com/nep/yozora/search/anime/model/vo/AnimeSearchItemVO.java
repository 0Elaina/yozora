package com.nep.yozora.search.anime.model.vo;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import com.nep.yozora.search.common.model.doc.AnimeEsDocument;
import com.nep.yozora.search.common.model.vo.AnimeCardCategoryVO;
import com.nep.yozora.search.common.model.vo.AnimeCardTagVO;

import lombok.Builder;

/**
 * C 端番剧搜索结果列表卡片视图
 */
@Builder
public record AnimeSearchItemVO(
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
        AnimeSearchHighlightVO highlights) {

    public static AnimeSearchItemVO of(
            AnimeEsDocument doc,
            String coverUrl,
            AnimeSearchHighlightVO highlights) {
        List<AnimeCardTagVO> tagVos = doc.tags() == null
                ? List.of()
                : doc.tags().stream().map(AnimeCardTagVO::of).toList();
        BigDecimal averageScore = doc.ratingCount() > 0
                ? BigDecimal.valueOf(doc.averageScore()).setScale(1, RoundingMode.HALF_UP)
                : null;
        return AnimeSearchItemVO.builder()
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
                .favoriteCount(doc.favoriteCount())
                .danmakuCount(doc.danmakuCount())
                .ratingCount(doc.ratingCount())
                .averageScore(averageScore)
                .commentCount(doc.commentCount())
                .highlights(highlights)
                .build();
    }
}
