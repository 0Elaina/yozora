package com.nep.yozora.search.anime.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.nep.yozora.anime.api.model.dto.AnimeCategoryBriefDTO;
import com.nep.yozora.anime.api.model.dto.AnimeIndexDocumentDTO;
import com.nep.yozora.anime.api.model.dto.AnimeTagBriefDTO;
import com.nep.yozora.anime.api.model.enums.AnimeRegion;
import com.nep.yozora.anime.api.model.enums.AnimeSeason;
import com.nep.yozora.anime.api.model.enums.BroadcastStatus;
import com.nep.yozora.interaction.api.model.dto.AnimeStatsInternalDTO;
import com.nep.yozora.search.anime.model.doc.AnimeEsStatsPatch;
import com.nep.yozora.search.common.model.doc.AnimeEsDocument;
import com.nep.yozora.search.config.properties.SearchScoringProperties;

class AnimeDocumentAssemblerTest {

    private final AnimeDocumentAssembler assembler = new AnimeDocumentAssembler(
            new SearchScoringProperties(5.0, 3.0, 2.0, 0.5, 3));

    @Test
    void assembleCombinesAnimeMetadataAndWeightedHotScore() {
        AnimeIndexDocumentDTO anime = AnimeIndexDocumentDTO.builder()
                .id(1001L)
                .title("葬送的芙莉莲")
                .originalTitle("葬送のフリーレン")
                .aliases(List.of("Frieren"))
                .summary("精灵魔法使的旅程")
                .coverObjectKey("images/2026/12/cover.webp")
                .category(new AnimeCategoryBriefDTO(1L, "tv", "TV动画"))
                .tags(List.of(new AnimeTagBriefDTO(10L, "奇幻"), new AnimeTagBriefDTO(11L, "治愈")))
                .studio("MADHOUSE")
                .region(AnimeRegion.JAPAN)
                .releaseDate(LocalDate.of(2023, 9, 29))
                .releaseYear(2023)
                .releaseSeason(AnimeSeason.AUTUMN)
                .broadcastWeekday(DayOfWeek.FRIDAY)
                .totalEpisodes(28)
                .publishedEpisodeCount(28)
                .broadcastStatus(BroadcastStatus.FINISHED)
                .createdAt(OffsetDateTime.of(2026, 12, 10, 10, 0, 0, 0, ZoneOffset.UTC))
                .updatedAt(OffsetDateTime.of(2026, 12, 11, 10, 0, 0, 0, ZoneOffset.UTC))
                .build();
        AnimeStatsInternalDTO stats = AnimeStatsInternalDTO.builder()
                .animeId(1001L)
                .favoriteCount(100)
                .ratingCount(3)
                .ratingSum(29)
                .commentCount(20)
                .danmakuCount(50)
                .build();

        AnimeEsDocument doc = assembler.assemble(anime, stats);

        assertThat(doc.id()).isEqualTo(1001L);
        assertThat(doc.tagIds()).containsExactly(10L, 11L);
        assertThat(doc.tagNames()).containsExactly("奇幻", "治愈");
        assertThat(doc.releaseDate()).isEqualTo("2023-09-29");
        assertThat(doc.averageScore()).isEqualTo(9.7);
        // 100*5 + 3*3 + 20*2 + 50*0.5 = 500 + 9 + 40 + 25 = 574.0
        assertThat(doc.hotScore()).isEqualTo(574.0);
    }

    @Test
    void buildStatsPatchDefaultsToZeroWhenStatsMissing() {
        AnimeEsStatsPatch patch = assembler.buildStatsPatch(null);

        assertThat(patch.favoriteCount()).isZero();
        assertThat(patch.ratingCount()).isZero();
        assertThat(patch.averageScore()).isEqualTo(0.0);
        assertThat(patch.hotScore()).isEqualTo(0.0);
    }
}
