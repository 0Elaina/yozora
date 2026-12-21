package com.nep.yozora.anime.sync.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.nep.yozora.anime.api.model.enums.AnimeRegion;
import com.nep.yozora.anime.api.model.enums.AnimeSeason;
import com.nep.yozora.anime.api.model.enums.BroadcastStatus;
import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.anime.sync.model.enums.SyncMode;
import com.nep.yozora.anime.sync.provider.model.ExternalAnimeDetail;

class AnimeFieldMergerTest {

    @Test
    void fillMissingProtectsManualEditsWhileRefreshingDynamicFields() {
        Anime existing = new Anime();
        existing.setTitle("管理员精修标题");
        existing.setSummary(null);
        existing.setStudio("MADHOUSE");
        existing.setReleaseDate(LocalDate.of(2023, 9, 29));
        existing.setReleaseYear(2024);
        existing.setReleaseSeason(AnimeSeason.WINTER);
        existing.setCoverFileId(100L);
        existing.setCoverObjectKey("images/old.jpg");
        existing.setBroadcastStatus(BroadcastStatus.AIRING);
        existing.setTotalEpisodes(12);

        ExternalAnimeDetail incoming = ExternalAnimeDetail.builder()
                .externalId("400602")
                .title("外部原标题")
                .summary("外部补齐简介")
                .studio("其他公司")
                .region(AnimeRegion.JAPAN)
                .releaseDate(LocalDate.of(2023, 9, 29))
                .releaseYear(2023)
                .releaseSeason(AnimeSeason.AUTUMN)
                .broadcastWeekday(DayOfWeek.FRIDAY)
                .totalEpisodes(28)
                .aliases(List.of("Frieren"))
                .build();

        AnimeFieldMerger.MergedAnimeFields merged = AnimeFieldMerger.merge(
                existing, incoming, BroadcastStatus.FINISHED, SyncCoverImporter.CoverImportResult.none(),
                SyncMode.FILL_MISSING);

        assertThat(merged.changed()).isTrue();
        AnimeFieldMerger.AnimeSyncSnapshot fields = merged.fields();
        assertThat(fields.title()).isEqualTo("管理员精修标题");
        assertThat(fields.studio()).isEqualTo("MADHOUSE");
        assertThat(fields.summary()).isEqualTo("外部补齐简介");
        assertThat(fields.releaseYear()).isEqualTo(2024);
        assertThat(fields.releaseSeason()).isEqualTo(AnimeSeason.WINTER);
        assertThat(fields.coverFileId()).isEqualTo(100L);
        assertThat(fields.broadcastStatus()).isEqualTo(BroadcastStatus.FINISHED);
        assertThat(fields.totalEpisodes()).isEqualTo(28);
        assertThat(fields.broadcastWeekday()).isEqualTo(DayOfWeek.FRIDAY);
    }

    @Test
    void overwriteMetadataUpdatesTextAndReplacesCoverWhenImported() {
        Anime existing = new Anime();
        existing.setTitle("旧标题");
        existing.setSummary("旧简介");
        existing.setReleaseYear(2020);
        existing.setCoverFileId(100L);
        existing.setCoverObjectKey("images/old.jpg");

        ExternalAnimeDetail incoming = ExternalAnimeDetail.builder()
                .externalId("400602")
                .title("新标题")
                .summary("新简介")
                .releaseDate(LocalDate.of(2023, 9, 29))
                .releaseYear(2023)
                .releaseSeason(AnimeSeason.SUMMER)
                .build();
        SyncCoverImporter.CoverImportResult newCover = new SyncCoverImporter.CoverImportResult(
                200L, "images/new.jpg", true, null);

        AnimeFieldMerger.MergedAnimeFields merged = AnimeFieldMerger.merge(
                existing, incoming, BroadcastStatus.AIRING, newCover, SyncMode.OVERWRITE_METADATA);

        AnimeFieldMerger.AnimeSyncSnapshot fields = merged.fields();
        assertThat(fields.title()).isEqualTo("新标题");
        assertThat(fields.summary()).isEqualTo("新简介");
        assertThat(fields.releaseYear()).isEqualTo(2023);
        assertThat(fields.releaseSeason()).isEqualTo(AnimeSeason.SUMMER);
        assertThat(fields.coverFileId()).isEqualTo(200L);
        assertThat(fields.coverObjectKey()).isEqualTo("images/new.jpg");
    }

    @Test
    void fillMissingDerivesMissingSeasonFromRetainedReleaseDate() {
        Anime existing = new Anime();
        existing.setTitle("番剧");
        existing.setReleaseDate(LocalDate.of(2024, 4, 5));
        existing.setReleaseYear(null);
        existing.setReleaseSeason(null);

        ExternalAnimeDetail incoming = ExternalAnimeDetail.builder()
                .externalId("400602")
                .title("番剧")
                .releaseDate(LocalDate.of(2023, 10, 1))
                .releaseYear(2023)
                .releaseSeason(AnimeSeason.AUTUMN)
                .build();

        AnimeFieldMerger.MergedAnimeFields merged = AnimeFieldMerger.merge(
                existing, incoming, BroadcastStatus.AIRING, SyncCoverImporter.CoverImportResult.none(),
                SyncMode.FILL_MISSING);

        assertThat(merged.fields().releaseDate()).isEqualTo(LocalDate.of(2024, 4, 5));
        assertThat(merged.fields().releaseYear()).isEqualTo(2024);
        assertThat(merged.fields().releaseSeason()).isEqualTo(AnimeSeason.SPRING);
    }
}
