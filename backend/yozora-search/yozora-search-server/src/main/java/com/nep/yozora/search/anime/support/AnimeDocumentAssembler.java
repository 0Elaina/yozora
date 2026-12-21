package com.nep.yozora.search.anime.support;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.springframework.stereotype.Component;

import com.nep.yozora.anime.api.model.dto.AnimeCategoryBriefDTO;
import com.nep.yozora.anime.api.model.dto.AnimeIndexDocumentDTO;
import com.nep.yozora.anime.api.model.dto.AnimeTagBriefDTO;
import com.nep.yozora.interaction.api.model.dto.AnimeStatsInternalDTO;
import com.nep.yozora.search.anime.model.doc.AnimeEsStatsPatch;
import com.nep.yozora.search.common.model.doc.AnimeEsCategory;
import com.nep.yozora.search.common.model.doc.AnimeEsDocument;
import com.nep.yozora.search.common.model.doc.AnimeEsTag;
import com.nep.yozora.search.config.properties.SearchScoringProperties;

import lombok.RequiredArgsConstructor;

/**
 * 番剧 ES 文档装配与互动热度/均分计算器
 */
@Component
@RequiredArgsConstructor
public class AnimeDocumentAssembler {

    private final SearchScoringProperties scoringProperties;

    /**
     * 组合番剧权威元数据与互动统计生成完整 ES 文档
     *
     * @param anime 番剧权威索引快照
     * @param stats 互动统计快照（缺失时按全 0 兜底）
     * @return 番剧 ES 文档
     */
    public AnimeEsDocument assemble(AnimeIndexDocumentDTO anime, AnimeStatsInternalDTO stats) {
        AnimeEsStatsPatch statsPatch = buildStatsPatch(stats);
        AnimeCategoryBriefDTO category = anime.category();
        List<AnimeTagBriefDTO> tags = anime.tags() == null ? List.of() : anime.tags();

        return AnimeEsDocument.builder()
                .id(anime.id())
                .title(anime.title())
                .originalTitle(anime.originalTitle())
                .aliases(anime.aliases() == null ? List.of() : anime.aliases())
                .summary(anime.summary())
                .coverObjectKey(anime.coverObjectKey())
                .category(category == null ? null : new AnimeEsCategory(category.id(), category.code(), category.name()))
                .tagIds(tags.stream().map(AnimeTagBriefDTO::id).toList())
                .tagNames(tags.stream().map(AnimeTagBriefDTO::name).toList())
                .tags(tags.stream().map(tag -> new AnimeEsTag(tag.id(), tag.name())).toList())
                .studio(anime.studio())
                .region(anime.region() == null ? null : anime.region().name())
                .releaseDate(anime.releaseDate() == null ? null : anime.releaseDate().format(DateTimeFormatter.ISO_LOCAL_DATE))
                .releaseYear(anime.releaseYear())
                .releaseSeason(anime.releaseSeason() == null ? null : anime.releaseSeason().name())
                .broadcastWeekday(anime.broadcastWeekday() == null ? null : anime.broadcastWeekday().name())
                .totalEpisodes(anime.totalEpisodes())
                .publishedEpisodeCount(anime.publishedEpisodeCount() != null ? anime.publishedEpisodeCount() : 0)
                .broadcastStatus(anime.broadcastStatus() == null ? null : anime.broadcastStatus().name())
                .favoriteCount(statsPatch.favoriteCount())
                .danmakuCount(statsPatch.danmakuCount())
                .ratingCount(statsPatch.ratingCount())
                .ratingSum(statsPatch.ratingSum())
                .averageScore(statsPatch.averageScore())
                .commentCount(statsPatch.commentCount())
                .hotScore(statsPatch.hotScore())
                .createdAt(anime.createdAt() == null ? null : anime.createdAt().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME))
                .updatedAt(anime.updatedAt() == null ? null : anime.updatedAt().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME))
                .build();
    }

    /**
     * 根据互动统计快照构建 ES 统计局部更新载荷（含均分与可配置加权综合热度）
     *
     * @param stats 互动统计快照（允许为空，空时按全 0 兜底）
     * @return 统计局部更新载荷
     */
    public AnimeEsStatsPatch buildStatsPatch(AnimeStatsInternalDTO stats) {
        int favoriteCount = stats != null ? Math.max(0, stats.favoriteCount()) : 0;
        int danmakuCount = stats != null ? Math.max(0, stats.danmakuCount()) : 0;
        int ratingCount = stats != null ? Math.max(0, stats.ratingCount()) : 0;
        long ratingSum = stats != null ? Math.max(0L, stats.ratingSum()) : 0L;
        int commentCount = stats != null ? Math.max(0, stats.commentCount()) : 0;

        double averageScore = ratingCount > 0
                ? BigDecimal.valueOf(ratingSum)
                        .divide(BigDecimal.valueOf(ratingCount), 1, RoundingMode.HALF_UP)
                        .doubleValue()
                : 0.0;
        double hotScore = calculateHotScore(favoriteCount, ratingCount, commentCount, danmakuCount);

        return AnimeEsStatsPatch.builder()
                .favoriteCount(favoriteCount)
                .danmakuCount(danmakuCount)
                .ratingCount(ratingCount)
                .ratingSum(ratingSum)
                .averageScore(averageScore)
                .commentCount(commentCount)
                .hotScore(hotScore)
                .build();
    }

    /**
     * 按配置权重计算番剧综合热度分（保留 2 位小数，便于排序与日志核查）
     */
    public double calculateHotScore(int favoriteCount, int ratingCount, int commentCount, int danmakuCount) {
        double raw = favoriteCount * scoringProperties.favoriteWeight()
                + ratingCount * scoringProperties.ratingCountWeight()
                + commentCount * scoringProperties.commentCountWeight()
                + danmakuCount * scoringProperties.danmakuWeight();
        return BigDecimal.valueOf(Math.max(0.0, raw))
                .setScale(2, RoundingMode.HALF_UP)
                .doubleValue();
    }
}
