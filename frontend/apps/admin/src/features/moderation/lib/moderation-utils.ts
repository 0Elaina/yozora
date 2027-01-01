import { EPISODE_TYPE_LABELS, type EpisodeType } from "@yozora/shared";
import dayjs from "dayjs";

export const MODERATION_PAGE_SIZES = new Set([10, 20, 50, 100]);

export type DateRangePreset = "today" | "7d" | "30d";

export const DATE_RANGE_PRESETS: ReadonlyArray<{
  key: DateRangePreset;
  label: string;
}> = [
  { key: "today", label: "今日" },
  { key: "7d", label: "近 7 天" },
  { key: "30d", label: "近 30 天" },
];

const POSITIVE_ID_PATTERN = /^[1-9]\d*$/;
const ISO_DATE_PATTERN = /^\d{4}-\d{2}-\d{2}$/;

export function parsePositiveInt(raw: string | null, fallback: number): number {
  if (!raw) return fallback;
  const parsed = Number.parseInt(raw, 10);
  return Number.isFinite(parsed) && parsed > 0 ? parsed : fallback;
}

export function parsePageSize(raw: string | null): number {
  const parsed = parsePositiveInt(raw, 20);
  return MODERATION_PAGE_SIZES.has(parsed) ? parsed : 20;
}

export function parsePositiveId(raw: string | null): string | undefined {
  if (!raw) return undefined;
  const trimmed = raw.trim();
  return POSITIVE_ID_PATTERN.test(trimmed) ? trimmed : undefined;
}

export function parseIsoDateParam(raw: string | null): string | undefined {
  if (!raw) return undefined;
  const trimmed = raw.trim();
  if (!ISO_DATE_PATTERN.test(trimmed)) return undefined;
  const parsed = dayjs(trimmed);
  return parsed.isValid() && parsed.format("YYYY-MM-DD") === trimmed
    ? trimmed
    : undefined;
}

export function parseEnumParam<T extends string>(
  raw: string | null,
  allowed: readonly T[],
): T | undefined {
  if (!raw) return undefined;
  return allowed.includes(raw as T) ? (raw as T) : undefined;
}

/** 将局部查询补丁合并到 URLSearchParams（自动清除空值、默认页码 1 与默认页大小 20） */
export function patchSearchParams(
  current: URLSearchParams,
  patch: Record<string, string | number | boolean | null | undefined>,
): URLSearchParams {
  const next = new URLSearchParams(current);
  for (const [key, rawValue] of Object.entries(patch)) {
    if (rawValue === undefined) continue;
    if (rawValue === null) {
      next.delete(key);
      continue;
    }
    if (key === "page" && Number(rawValue) <= 1) {
      next.delete(key);
      continue;
    }
    if (key === "size" && Number(rawValue) === 20) {
      next.delete(key);
      continue;
    }
    const text =
      typeof rawValue === "string" ? rawValue.trim() : String(rawValue);
    if (text) next.set(key, text);
    else next.delete(key);
  }
  return next;
}

/** 将本地自然日（YYYY-MM-DD）区间转换为后端 ISO-8601 UTC 闭区间参数 */
export function buildUtcDateRange(
  dateFrom?: string,
  dateTo?: string,
): { createdFrom?: string; createdTo?: string } {
  const effectiveFrom =
    dateFrom && dateTo && dateFrom > dateTo ? dateTo : dateFrom;
  const effectiveTo =
    dateFrom && dateTo && dateFrom > dateTo ? dateFrom : dateTo;

  return {
    createdFrom: effectiveFrom
      ? dayjs(effectiveFrom).startOf("day").toISOString()
      : undefined,
    createdTo: effectiveTo
      ? dayjs(effectiveTo).endOf("day").toISOString()
      : undefined,
  };
}

/** 生成相对今天的本地自然日快捷预设区间 */
export function getDatePresetRange(preset: DateRangePreset): {
  dateFrom: string;
  dateTo: string;
} {
  const today = dayjs().startOf("day");
  const daysBack = preset === "today" ? 0 : preset === "7d" ? 6 : 29;
  return {
    dateFrom: today.subtract(daysBack, "day").format("YYYY-MM-DD"),
    dateTo: today.format("YYYY-MM-DD"),
  };
}

/** 判断当前日期区间是否命中某快捷预设 */
export function detectDatePreset(
  dateFrom?: string,
  dateTo?: string,
): DateRangePreset | null {
  if (!dateFrom || !dateTo) return null;
  for (const preset of DATE_RANGE_PRESETS) {
    const range = getDatePresetRange(preset.key);
    if (range.dateFrom === dateFrom && range.dateTo === dateTo) {
      return preset.key;
    }
  }
  return null;
}

export function formatAnimeDisplay(
  animeTitle: string | null | undefined,
  animeId: string,
): string {
  return animeTitle?.trim() || `已删除番剧 #${animeId}`;
}

export function formatEpisodeDisplay(
  episodeType: EpisodeType | null | undefined,
  episodeNumber: string | null | undefined,
  episodeTitle: string | null | undefined,
  episodeId: string,
): string {
  if (!episodeType && !episodeNumber) {
    return `分集 #${episodeId}`;
  }
  const typePrefix = episodeType ? EPISODE_TYPE_LABELS[episodeType] : "分集";
  const numPart = episodeNumber ? ` 第 ${episodeNumber} 集` : "";
  const titlePart = episodeTitle?.trim() ? ` · ${episodeTitle.trim()}` : "";
  return `${typePrefix}${numPart}${titlePart}`;
}

export function formatUserDisplay(
  nickname: string | null | undefined,
  username: string | null | undefined,
  userId: string,
): { primary: string; secondary: string } {
  const name = nickname?.trim();
  const handle = username?.trim();
  if (name) {
    return { primary: name, secondary: handle ? `@${handle}` : `#${userId}` };
  }
  if (handle) {
    return { primary: `@${handle}`, secondary: `#${userId}` };
  }
  return { primary: `用户 #${userId}`, secondary: "已注销或不可用" };
}
