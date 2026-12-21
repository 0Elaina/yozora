package com.nep.yozora.anime.sync.support;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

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

        String title = overwrite && StringUtils.hasText(incoming.title())
                ? incoming.title()
                : (StringUtils.hasText(existing.getTitle()) ? existing.getTitle() : incoming.title());
        String originalTitle = mergeNullableText(existing.getOriginalTitle(), incoming.originalTitle(), overwrite);
        List<String> existingAliases = existing.getAliases() != null ? existing.getAliases() : List.of();
        List<String> incomingAliases = incoming.aliases() != null ? incoming.aliases() : List.of();
        List<String> aliases = overwrite && !incomingAliases.isEmpty()
                ? incomingAliases
                : (!existingAliases.isEmpty() ? existingAliases : incomingAliases);
        String summary = mergeNullableText(existing.getSummary(), incoming.summary(), overwrite);
        String studio = mergeNullableText(existing.getStudio(), incoming.studio(), overwrite);
        AnimeRegion region = overwrite && incoming.region() != null
                ? incoming.region()
                : (existing.getRegion() != null ? existing.getRegion() : incoming.region());
        LocalDate releaseDate = overwrite && incoming.releaseDate() != null
                ? incoming.releaseDate()
                : (existing.getReleaseDate() != null ? existing.getReleaseDate() : incoming.releaseDate());
        Integer releaseYear = releaseDate != null
                ? Integer.valueOf(releaseDate.getYear())
                : (existing.getReleaseYear() != null ? existing.getReleaseYear() : incoming.releaseYear());
        AnimeSeason releaseSeason = overwrite && incoming.releaseSeason() != null
                ? incoming.releaseSeason()
                : (existing.getReleaseSeason() != null ? existing.getReleaseSeason() : incoming.releaseSeason());

        // 动态进展字段在 FILL_MISSING 与 OVERWRITE_METADATA 模式下均按外部最新值刷新
        DayOfWeek broadcastWeekday = incoming.broadcastWeekday() != null
                ? incoming.broadcastWeekday()
                : existing.getBroadcastWeekday();
        Integer totalEpisodes = incoming.totalEpisodes() != null
                ? incoming.totalEpisodes()
                : existing.getTotalEpisodes();
        BroadcastStatus broadcastStatus = derivedStatus != null ? derivedStatus : existing.getBroadcastStatus();

        Long coverFileId = coverResult.imported() ? coverResult.fileId() : existing.getCoverFileId();
        String coverObjectKey = coverResult.imported() ? coverResult.objectKey() : existing.getCoverObjectKey();

        boolean changed = !Objects.equals(existing.getTitle(), title)
                || !Objects.equals(existing.getOriginalTitle(), originalTitle)
                || !Objects.equals(existingAliases, aliases)
                || !Objects.equals(existing.getSummary(), summary)
                || !Objects.equals(existing.getCoverFileId(), coverFileId)
                || !Objects.equals(existing.getCoverObjectKey(), coverObjectKey)
                || !Objects.equals(existing.getStudio(), studio)
                || existing.getRegion() != region
                || !Objects.equals(existing.getReleaseDate(), releaseDate)
                || !Objects.equals(existing.getReleaseYear(), releaseYear)
                || existing.getReleaseSeason() != releaseSeason
                || existing.getBroadcastWeekday() != broadcastWeekday
                || !Objects.equals(existing.getTotalEpisodes(), totalEpisodes)
                || existing.getBroadcastStatus() != broadcastStatus;

        return new MergedAnimeFields(
                title, originalTitle, aliases, summary, coverFileId, coverObjectKey,
                studio, region, releaseDate, releaseYear, releaseSeason,
                broadcastWeekday, totalEpisodes, broadcastStatus, changed);
    }

    private static String mergeNullableText(String current, String incoming, boolean overwrite) {
        if (overwrite) {
            return StringUtils.hasText(incoming) ? incoming : current;
        }
        return StringUtils.hasText(current) ? current : incoming;
    }

    public record MergedAnimeFields(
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
            BroadcastStatus broadcastStatus,
            boolean changed) {
    }
}
