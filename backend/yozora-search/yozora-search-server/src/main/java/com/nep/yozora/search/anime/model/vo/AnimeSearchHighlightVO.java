package com.nep.yozora.search.anime.model.vo;

import java.util.List;
import java.util.Map;

import lombok.Builder;

/**
 * 搜索关键词匹配高亮片段（已由 ES 执行 HTML 转义并使用 mark 标签包裹命中词）
 */
@Builder
public record AnimeSearchHighlightVO(
        String title,
        String originalTitle,
        String alias,
        String studio,
        String summary) {

    public static AnimeSearchHighlightVO fromEsHighlight(Map<String, List<String>> highlight) {
        if (highlight == null || highlight.isEmpty()) {
            return null;
        }
        String title = firstOrNull(highlight.get("title"));
        String originalTitle = firstOrNull(highlight.get("originalTitle"));
        String alias = firstOrNull(highlight.get("aliases"));
        String studio = firstOrNull(highlight.get("studio"));
        String summary = firstOrNull(highlight.get("summary"));
        if (title == null && originalTitle == null && alias == null && studio == null && summary == null) {
            return null;
        }
        return AnimeSearchHighlightVO.builder()
                .title(title)
                .originalTitle(originalTitle)
                .alias(alias)
                .studio(studio)
                .summary(summary)
                .build();
    }

    private static String firstOrNull(List<String> fragments) {
        return fragments != null && !fragments.isEmpty() ? fragments.getFirst() : null;
    }
}
