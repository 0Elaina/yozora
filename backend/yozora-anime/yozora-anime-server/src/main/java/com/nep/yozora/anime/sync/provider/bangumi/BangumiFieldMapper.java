package com.nep.yozora.anime.sync.provider.bangumi;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.util.StringUtils;

import com.nep.yozora.anime.api.model.enums.AnimeRegion;
import com.nep.yozora.anime.api.model.enums.AnimeSeason;
import com.nep.yozora.anime.api.model.enums.BroadcastStatus;
import com.nep.yozora.anime.api.model.enums.EpisodeType;
import com.nep.yozora.anime.sync.provider.bangumi.model.BangumiCalendarPayload;
import com.nep.yozora.anime.sync.provider.bangumi.model.BangumiEpisodePayload;
import com.nep.yozora.anime.sync.provider.bangumi.model.BangumiSubjectPayload;
import com.nep.yozora.anime.sync.provider.model.ExternalAnimeDetail;
import com.nep.yozora.anime.sync.provider.model.ExternalAnimeSummary;
import com.nep.yozora.anime.sync.provider.model.ExternalEpisodeDetail;
import com.nep.yozora.anime.sync.provider.model.ExternalTagItem;

import tools.jackson.databind.JsonNode;

/**
 * Bangumi API v0 载荷到标准化外部番剧/分集模型的无状态字段映射工具
 */
public final class BangumiFieldMapper {

    private static final Pattern DATE_PATTERN = Pattern.compile("(\\d{4})[-/年.](\\d{1,2})[-/月.](\\d{1,2})");
    private static final Pattern INT_PATTERN = Pattern.compile("(\\d{1,4})");
    private static final String SUBJECT_URL_PREFIX = "https://bgm.tv/subject/";

    private BangumiFieldMapper() {
    }

    public static ExternalAnimeSummary toSummary(BangumiSubjectPayload payload) {
        String title = resolvePrimaryTitle(payload.nameCn(), payload.name(), null);
        String originalTitle = cleanTruncate(payload.name(), 120);
        String coverUrl = payload.images() != null ? payload.images().bestCoverUrl() : cleanTruncate(payload.image(), 512);
        LocalDate releaseDate = parseDate(payload.date());
        Integer totalEpisodes = resolvePositiveEpisodes(payload.totalEpisodes(), payload.eps(), null);
        return ExternalAnimeSummary.builder()
                .externalId(String.valueOf(payload.id()))
                .title(title)
                .originalTitle(originalTitle)
                .summary(cleanTruncate(payload.summary(), 500))
                .coverUrl(coverUrl)
                .platform(cleanTruncate(payload.platform(), 32))
                .releaseDate(releaseDate)
                .totalEpisodes(totalEpisodes)
                .externalScore(payload.rating() != null ? payload.rating().score() : null)
                .externalUrl(SUBJECT_URL_PREFIX + payload.id())
                .build();
    }

    public static ExternalAnimeSummary toCalendarSummary(BangumiCalendarPayload.BangumiCalendarItem item, DayOfWeek day) {
        String title = resolvePrimaryTitle(item.nameCn(), item.name(), null);
        String coverUrl = item.images() != null ? item.images().bestCoverUrl() : null;
        DayOfWeek weekday = item.airWeekday() != null && item.airWeekday() >= 1 && item.airWeekday() <= 7
                ? DayOfWeek.of(item.airWeekday())
                : day;
        return ExternalAnimeSummary.builder()
                .externalId(String.valueOf(item.id()))
                .title(title)
                .originalTitle(cleanTruncate(item.name(), 120))
                .summary(cleanTruncate(item.summary(), 500))
                .coverUrl(coverUrl)
                .platform("TV")
                .releaseDate(parseDate(item.airDate()))
                .broadcastWeekday(weekday)
                .totalEpisodes(item.eps() != null && item.eps() > 0 ? item.eps() : null)
                .externalScore(item.rating() != null ? item.rating().score() : null)
                .externalUrl(SUBJECT_URL_PREFIX + item.id())
                .build();
    }

    public static ExternalAnimeDetail toDetail(BangumiSubjectPayload payload) {
        String infoboxCn = firstInfoboxText(payload.infobox(), "中文名");
        String title = resolvePrimaryTitle(payload.nameCn(), payload.name(), infoboxCn);
        String originalTitle = cleanTruncate(payload.name(), 120);
        List<String> aliases = extractAliases(payload.infobox(), title, originalTitle);
        String studio = cleanTruncate(firstInfoboxText(payload.infobox(), "动画制作", "制作"), 64);

        LocalDate releaseDate = parseDate(payload.date());
        if (releaseDate == null) {
            releaseDate = parseDate(firstInfoboxText(payload.infobox(), "放送开始", "上映年度", "发售日"));
        }
        Integer releaseYear = releaseDate != null ? releaseDate.getYear() : null;
        AnimeSeason releaseSeason = deriveSeason(releaseDate);
        DayOfWeek weekday = parseWeekday(firstInfoboxText(payload.infobox(), "放送星期"));
        Integer totalEpisodes = resolvePositiveEpisodes(
                payload.totalEpisodes(),
                payload.eps(),
                parsePositiveInt(firstInfoboxText(payload.infobox(), "话数")));

        List<ExternalTagItem> tags = extractTags(payload.tags());
        AnimeRegion region = inferRegion(payload.infobox(), tags, payload.name());
        BroadcastStatus broadcastStatus = deriveBroadcastStatus(releaseDate, totalEpisodes, List.of());

        String coverUrl = payload.images() != null ? payload.images().bestCoverUrl() : cleanTruncate(payload.image(), 512);
        return ExternalAnimeDetail.builder()
                .externalId(String.valueOf(payload.id()))
                .externalUrl(SUBJECT_URL_PREFIX + payload.id())
                .title(title)
                .originalTitle(originalTitle)
                .aliases(aliases)
                .summary(cleanTruncate(payload.summary(), 2000))
                .coverUrl(coverUrl)
                .platform(cleanTruncate(payload.platform(), 32))
                .studio(studio)
                .region(region)
                .releaseDate(releaseDate)
                .releaseYear(releaseYear)
                .releaseSeason(releaseSeason)
                .broadcastWeekday(weekday)
                .totalEpisodes(totalEpisodes)
                .broadcastStatus(broadcastStatus)
                .tags(tags)
                .build();
    }

    public static ExternalEpisodeDetail toEpisode(BangumiEpisodePayload payload) {
        EpisodeType type = mapEpisodeType(payload.type());
        if (type == null || payload.id() == null) {
            return null;
        }
        Double rawNum = payload.ep() != null && payload.ep() > 0 ? payload.ep() : payload.sort();
        String number = formatEpisodeNumber(rawNum, payload.id());
        String primaryTitle = StringUtils.hasText(payload.nameCn())
                ? payload.nameCn().strip()
                : (StringUtils.hasText(payload.name()) ? payload.name().strip() : fallbackEpisodeTitle(type, number));
        String originalTitle = cleanTruncate(payload.name(), 200);
        int sortOrder = computeSortOrder(type, payload.sort(), rawNum);

        return ExternalEpisodeDetail.builder()
                .externalEpisodeId(String.valueOf(payload.id()))
                .episodeType(type)
                .episodeNumber(cleanTruncate(number, 32))
                .title(cleanTruncate(primaryTitle, 200))
                .originalTitle(originalTitle)
                .summary(cleanTruncate(payload.desc(), 2000))
                .airDate(parseDate(payload.airdate()))
                .sortOrder(sortOrder)
                .build();
    }

    /**
     * 结合分集播出日期与总集数精确推导连载状态
     */
    public static BroadcastStatus deriveBroadcastStatus(
            LocalDate releaseDate,
            Integer totalEpisodes,
            List<ExternalEpisodeDetail> episodes) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        if (releaseDate != null && releaseDate.isAfter(today)) {
            return BroadcastStatus.UPCOMING;
        }

        List<ExternalEpisodeDetail> mainEpisodes = episodes == null
                ? List.of()
                : episodes.stream().filter(ep -> ep.episodeType() == EpisodeType.MAIN).toList();
        if (!mainEpisodes.isEmpty()) {
            long airedCount = mainEpisodes.stream()
                    .filter(ep -> ep.airDate() != null && !ep.airDate().isAfter(today))
                    .count();
            boolean hasUpcoming = mainEpisodes.stream()
                    .anyMatch(ep -> ep.airDate() != null && ep.airDate().isAfter(today));
            if (totalEpisodes != null && totalEpisodes > 0 && airedCount >= totalEpisodes && !hasUpcoming) {
                return BroadcastStatus.FINISHED;
            }
            LocalDate latestAirDate = mainEpisodes.stream()
                    .map(ExternalEpisodeDetail::airDate)
                    .filter(d -> d != null)
                    .max(LocalDate::compareTo)
                    .orElse(null);
            if (latestAirDate != null
                    && latestAirDate.isBefore(today.minusDays(7))
                    && !hasUpcoming
                    && (totalEpisodes == null || mainEpisodes.size() >= totalEpisodes)) {
                return BroadcastStatus.FINISHED;
            }
            if (releaseDate != null && releaseDate.isBefore(today.minusYears(1)) && !hasUpcoming) {
                return BroadcastStatus.FINISHED;
            }
            return BroadcastStatus.AIRING;
        }

        if (releaseDate == null) {
            return BroadcastStatus.UPCOMING;
        }
        return releaseDate.isBefore(today.minusMonths(6)) ? BroadcastStatus.FINISHED : BroadcastStatus.AIRING;
    }

    public static AnimeSeason deriveSeason(LocalDate releaseDate) {
        if (releaseDate == null) {
            return null;
        }
        return switch (releaseDate.getMonthValue()) {
            case 1, 2, 3 -> AnimeSeason.WINTER;
            case 4, 5, 6 -> AnimeSeason.SPRING;
            case 7, 8, 9 -> AnimeSeason.SUMMER;
            default -> AnimeSeason.AUTUMN;
        };
    }

    public static LocalDate parseDate(String raw) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        String trimmed = raw.strip();
        try {
            return LocalDate.parse(trimmed);
        } catch (DateTimeParseException ignored) {
            Matcher matcher = DATE_PATTERN.matcher(trimmed);
            if (!matcher.find()) {
                return null;
            }
            try {
                int year = Integer.parseInt(matcher.group(1));
                int month = Integer.parseInt(matcher.group(2));
                int day = Integer.parseInt(matcher.group(3));
                if (year < 1900 || year > 2100 || month < 1 || month > 12 || day < 1 || day > 31) {
                    return null;
                }
                return LocalDate.of(year, month, day);
            } catch (RuntimeException ex) {
                return null;
            }
        }
    }

    public static DayOfWeek parseWeekday(String raw) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        String s = raw.strip();
        if (s.contains("一") || s.equalsIgnoreCase("MONDAY")) {
            return DayOfWeek.MONDAY;
        }
        if (s.contains("二") || s.equalsIgnoreCase("TUESDAY")) {
            return DayOfWeek.TUESDAY;
        }
        if (s.contains("三") || s.equalsIgnoreCase("WEDNESDAY")) {
            return DayOfWeek.WEDNESDAY;
        }
        if (s.contains("四") || s.equalsIgnoreCase("THURSDAY")) {
            return DayOfWeek.THURSDAY;
        }
        if (s.contains("五") || s.equalsIgnoreCase("FRIDAY")) {
            return DayOfWeek.FRIDAY;
        }
        if (s.contains("六") || s.equalsIgnoreCase("SATURDAY")) {
            return DayOfWeek.SATURDAY;
        }
        if (s.contains("日") || s.contains("天") || s.equalsIgnoreCase("SUNDAY")) {
            return DayOfWeek.SUNDAY;
        }
        return null;
    }

    private static EpisodeType mapEpisodeType(Integer bgmType) {
        if (bgmType == null) {
            return null;
        }
        return switch (bgmType) {
            case 0 -> EpisodeType.MAIN;
            case 1 -> EpisodeType.SP;
            case 4 -> EpisodeType.PV;
            default -> null;
        };
    }

    private static String formatEpisodeNumber(Double rawNum, Long fallbackId) {
        if (rawNum == null) {
            return String.valueOf(fallbackId);
        }
        BigDecimal bd = BigDecimal.valueOf(rawNum).stripTrailingZeros();
        return bd.scale() <= 0 ? bd.toPlainString() : bd.toPlainString();
    }

    private static String fallbackEpisodeTitle(EpisodeType type, String number) {
        return switch (type) {
            case MAIN -> "第 " + number + " 话";
            case SP -> "SP " + number;
            case PV -> "PV " + number;
        };
    }

    private static int computeSortOrder(EpisodeType type, Double sort, Double ep) {
        double base = sort != null && sort >= 0 ? sort : (ep != null && ep >= 0 ? ep : 0.0);
        int scaled = (int) Math.min(90_000L, Math.round(base * 10.0));
        int offset = switch (type) {
            case MAIN -> 0;
            case SP -> 100_000;
            case PV -> 200_000;
        };
        return Math.clamp(offset + scaled, 0, 999_999);
    }

    private static String resolvePrimaryTitle(String nameCn, String name, String infoboxCn) {
        if (StringUtils.hasText(nameCn)) {
            return cleanTruncate(nameCn, 120);
        }
        if (StringUtils.hasText(infoboxCn)) {
            return cleanTruncate(infoboxCn, 120);
        }
        if (StringUtils.hasText(name)) {
            return cleanTruncate(name, 120);
        }
        return "未命名番剧";
    }

    private static String firstInfoboxText(List<BangumiSubjectPayload.BangumiInfoboxItem> infobox, String... keys) {
        if (infobox == null || infobox.isEmpty()) {
            return null;
        }
        for (String targetKey : keys) {
            for (BangumiSubjectPayload.BangumiInfoboxItem item : infobox) {
                if (item == null || !targetKey.equals(item.key()) || item.value() == null) {
                    continue;
                }
                String extracted = extractNodeText(item.value());
                if (StringUtils.hasText(extracted)) {
                    return extracted;
                }
            }
        }
        return null;
    }

    private static List<String> extractAliases(
            List<BangumiSubjectPayload.BangumiInfoboxItem> infobox,
            String title,
            String originalTitle) {
        if (infobox == null || infobox.isEmpty()) {
            return List.of();
        }
        Set<String> result = new LinkedHashSet<>();
        for (BangumiSubjectPayload.BangumiInfoboxItem item : infobox) {
            if (item == null || !"别名".equals(item.key()) || item.value() == null) {
                continue;
            }
            JsonNode value = item.value();
            if (value.isString()) {
                addAlias(result, value.asString(), title, originalTitle);
            } else if (value.isArray()) {
                for (JsonNode entry : value) {
                    JsonNode vNode = entry.get("v");
                    if (vNode != null && vNode.isString()) {
                        addAlias(result, vNode.asString(), title, originalTitle);
                    } else if (entry.isString()) {
                        addAlias(result, entry.asString(), title, originalTitle);
                    }
                    if (result.size() >= 20) {
                        break;
                    }
                }
            }
        }
        return List.copyOf(result);
    }

    private static void addAlias(Set<String> target, String candidate, String title, String originalTitle) {
        if (!StringUtils.hasText(candidate) || target.size() >= 20) {
            return;
        }
        String cleaned = cleanTruncate(candidate, 120);
        if (!cleaned.equalsIgnoreCase(title)
                && (originalTitle == null || !cleaned.equalsIgnoreCase(originalTitle))) {
            target.add(cleaned);
        }
    }

    private static List<ExternalTagItem> extractTags(List<BangumiSubjectPayload.BangumiTag> rawTags) {
        if (rawTags == null || rawTags.isEmpty()) {
            return List.of();
        }
        List<ExternalTagItem> result = new ArrayList<>();
        for (BangumiSubjectPayload.BangumiTag tag : rawTags) {
            if (tag == null || !StringUtils.hasText(tag.name())) {
                continue;
            }
            String cleaned = tag.name().strip();
            if (cleaned.length() <= 32) {
                result.add(new ExternalTagItem(cleaned, tag.count() != null ? tag.count() : 0));
            }
        }
        return result;
    }

    private static AnimeRegion inferRegion(
            List<BangumiSubjectPayload.BangumiInfoboxItem> infobox,
            List<ExternalTagItem> tags,
            String originalName) {
        String rawRegion = firstInfoboxText(infobox, "地区", "国家/地区", "制片国家/地区");
        AnimeRegion fromInfobox = matchRegionKeyword(rawRegion);
        if (fromInfobox != null) {
            return fromInfobox;
        }
        for (ExternalTagItem tag : tags) {
            AnimeRegion fromTag = matchRegionKeyword(tag.name());
            if (fromTag != null) {
                return fromTag;
            }
        }
        if (containsJapaneseKana(originalName)) {
            return AnimeRegion.JAPAN;
        }
        return null;
    }

    private static AnimeRegion matchRegionKeyword(String text) {
        if (!StringUtils.hasText(text)) {
            return null;
        }
        String lower = text.strip().toLowerCase(Locale.ROOT);
        if (lower.contains("日本") || lower.equals("japan")) {
            return AnimeRegion.JAPAN;
        }
        if (lower.contains("中国") || lower.contains("国产") || lower.contains("大陆")
                || lower.contains("台湾") || lower.contains("香港") || lower.equals("china")) {
            return AnimeRegion.CHINA;
        }
        if (lower.contains("欧美") || lower.contains("美国") || lower.contains("英国")
                || lower.contains("法国") || lower.contains("加拿大")) {
            return AnimeRegion.WESTERN;
        }
        return null;
    }

    private static boolean containsJapaneseKana(String text) {
        if (!StringUtils.hasText(text)) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if ((c >= '\u3040' && c <= '\u309F') || (c >= '\u30A0' && c <= '\u30FF')) {
                return true;
            }
        }
        return false;
    }

    private static String extractNodeText(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isString()) {
            return node.asString().strip();
        }
        if (node.isArray()) {
            List<String> parts = new ArrayList<>();
            for (JsonNode item : node) {
                JsonNode v = item.get("v");
                if (v != null && v.isString() && StringUtils.hasText(v.asString())) {
                    parts.add(v.asString().strip());
                } else if (item.isString() && StringUtils.hasText(item.asString())) {
                    parts.add(item.asString().strip());
                }
            }
            return parts.isEmpty() ? null : String.join(" / ", parts);
        }
        return null;
    }

    private static Integer resolvePositiveEpisodes(Integer totalEpisodes, Integer eps, Integer infoboxEps) {
        if (totalEpisodes != null && totalEpisodes > 0 && totalEpisodes <= 9999) {
            return totalEpisodes;
        }
        if (eps != null && eps > 0 && eps <= 9999) {
            return eps;
        }
        if (infoboxEps != null && infoboxEps > 0 && infoboxEps <= 9999) {
            return infoboxEps;
        }
        return null;
    }

    private static Integer parsePositiveInt(String raw) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        Matcher matcher = INT_PATTERN.matcher(raw);
        if (!matcher.find()) {
            return null;
        }
        int parsed = Integer.parseInt(matcher.group(1));
        return parsed > 0 ? parsed : null;
    }

    private static String cleanTruncate(String raw, int maxLength) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        String cleaned = raw.strip();
        return cleaned.length() <= maxLength ? cleaned : cleaned.substring(0, maxLength);
    }
}
