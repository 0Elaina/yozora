package com.nep.yozora.search.anime.model.vo;

import java.math.BigDecimal;
import java.math.RoundingMode;

import com.nep.yozora.search.common.model.doc.AnimeSuggestionEsDoc;

import lombok.Builder;

/**
 * C 端搜索框联想下拉轻量番剧卡片视图
 */
@Builder
public record AnimeSuggestionVO(
        String id,
        String title,
        String originalTitle,
        String coverUrl,
        Integer releaseYear,
        String categoryName,
        BigDecimal averageScore) {

    public static AnimeSuggestionVO of(AnimeSuggestionEsDoc doc, String coverUrl) {
        BigDecimal averageScore = doc.resolvedRatingCount() > 0
                ? BigDecimal.valueOf(doc.resolvedAverageScore()).setScale(1, RoundingMode.HALF_UP)
                : null;
        return AnimeSuggestionVO.builder()
                .id(doc.id() != null ? String.valueOf(doc.id()) : null)
                .title(doc.title())
                .originalTitle(doc.originalTitle())
                .coverUrl(coverUrl)
                .releaseYear(doc.releaseYear())
                .categoryName(doc.category() != null ? doc.category().name() : null)
                .averageScore(averageScore)
                .build();
    }
}
