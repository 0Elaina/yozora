package com.nep.yozora.anime.sync.support;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

import org.springframework.util.StringUtils;

import com.nep.yozora.anime.api.model.enums.AnimeRegion;
import com.nep.yozora.anime.api.model.enums.AnimeSeason;
import com.nep.yozora.anime.api.model.enums.BroadcastStatus;
import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.anime.sync.model.enums.SyncMode;
import com.nep.yozora.anime.sync.provider.model.ExternalAnimeDetail;

/**
 * 番剧外部增量同步字段合并工具
 * 严格保护 publishStatus、categoryId 与横幅头图，按 FILL_MISSING / OVERWRITE_METADATA 策略计算最终字段
 */
public final class AnimeFieldMerger {

    private AnimeFieldMerger() {
    }

    public static MergedAnimeFields merge(
            Anime existing,
            ExternalAnimeDetail incoming,
            BroadcastStatus derivedStatus,
            SyncCoverImporter.CoverImportResult coverResult,
            SyncMode mode) {
        boolean overwrite = mode == SyncMode.OVERWRITE_METADATA;

        AnimeSyncSnapshot before = AnimeSyncSnapshot.from(existing);
        List<String> incomingAliases = incoming.aliases() != null ? incoming.aliases() : List.of();

        LocalDate releaseDate = overwrite && incoming.releaseDate() != null
                ? incoming.releaseDate()
                : (before.releaseDate() != null ? before.releaseDate() : incoming.releaseDate());
        Integer releaseYear = resolveReleaseYear(before.releaseYear(), releaseDate, incoming, overwrite);
        AnimeSeason releaseSeason = resolveReleaseSeason(before.releaseSeason(), releaseDate, incoming, overwrite);

        AnimeSyncSnapshot after = new AnimeSyncSnapshot(
                overwrite && StringUtils.hasText(incoming.title())
                        ? incoming.title()
                        : (StringUtils.hasText(before.title()) ? before.title() : incoming.title()),
                mergeNullableText(before.originalTitle(), incoming.originalTitle(), overwrite),
                overwrite && !incomingAliases.isEmpty()
                        ? incomingAliases
                        : (!before.aliases().isEmpty() ? before.aliases() : incomingAliases),
                mergeNullableText(before.summary(), incoming.summary(), overwrite),
                coverResult.imported() ? coverResult.fileId() : before.coverFileId(),
                coverResult.imported() ? coverResult.objectKey() : before.coverObjectKey(),
                mergeNullableText(before.studio(), incoming.studio(), overwrite),
                overwrite && incoming.region() != null
                        ? incoming.region()
                        : (before.region() != null ? before.region() : incoming.region()),
                releaseDate,
                releaseYear,
                releaseSeason,
                // 动态进展字段在两种模式下均按外部最新值刷新
                incoming.broadcastWeekday() != null ? incoming.broadcastWeekday() : before.broadcastWeekday(),
                incoming.totalEpisodes() != null ? incoming.totalEpisodes() : before.totalEpisodes(),
                derivedStatus != null ? derivedStatus : before.broadcastStatus());

        return new MergedAnimeFields(after, !before.equals(after));
    }

    private static Integer resolveReleaseYear(
            Integer existingYear,
            LocalDate mergedReleaseDate,
            ExternalAnimeDetail incoming,
            boolean overwrite) {
        if (overwrite) {
            if (incoming.releaseDate() != null) {
                return Integer.valueOf(incoming.releaseDate().getYear());
            }
            if (incoming.releaseYear() != null) {
                return incoming.releaseYear();
            }
            return existingYear != null
                    ? existingYear
                    : (mergedReleaseDate != null ? Integer.valueOf(mergedReleaseDate.getYear()) : null);
        }
        if (existingYear != null) {
            return existingYear;
        }
        if (mergedReleaseDate != null) {
            return Integer.valueOf(mergedReleaseDate.getYear());
        }
        return incoming.releaseYear();
    }

    private static AnimeSeason resolveReleaseSeason(
            AnimeSeason existingSeason,
            LocalDate mergedReleaseDate,
            ExternalAnimeDetail incoming,
            boolean overwrite) {
        if (overwrite) {
            if (incoming.releaseDate() != null) {
                return incoming.releaseSeason() != null
                        ? incoming.releaseSeason()
                        : AnimeSeason.fromDate(incoming.releaseDate());
            }
            if (incoming.releaseSeason() != null) {
                return incoming.releaseSeason();
            }
            return existingSeason != null ? existingSeason : AnimeSeason.fromDate(mergedReleaseDate);
        }
        if (existingSeason != null) {
            return existingSeason;
        }
        if (mergedReleaseDate != null) {
            return AnimeSeason.fromDate(mergedReleaseDate);
        }
        return incoming.releaseSeason();
    }

    private static String mergeNullableText(String current, String incoming, boolean overwrite) {
        if (overwrite) {
            return StringUtils.hasText(incoming) ? incoming : current;
        }
        return StringUtils.hasText(current) ? current : incoming;
    }

    public record AnimeSyncSnapshot(
            String title,
            String originalTitle,
            List<String> aliases,
            String summary,
            Long coverFileId,
            String coverObjectKey,
            String studio,
            AnimeRegion region,
            LocalDate releaseDate,
            Integer releaseYear,
            AnimeSeason releaseSeason,
            DayOfWeek broadcastWeekday,
            Integer totalEpisodes,
            BroadcastStatus broadcastStatus) {

        public static AnimeSyncSnapshot from(Anime anime) {
            return new AnimeSyncSnapshot(
                    anime.getTitle(),
                    anime.getOriginalTitle(),
                    anime.getAliases() != null ? anime.getAliases() : List.of(),
                    anime.getSummary(),
                    anime.getCoverFileId(),
                    anime.getCoverObjectKey(),
                    anime.getStudio(),
                    anime.getRegion(),
                    anime.getReleaseDate(),
                    anime.getReleaseYear(),
                    anime.getReleaseSeason(),
                    anime.getBroadcastWeekday(),
                    anime.getTotalEpisodes(),
                    anime.getBroadcastStatus());
        }
    }

    public record MergedAnimeFields(AnimeSyncSnapshot fields, boolean changed) {
    }
}
