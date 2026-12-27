import dayjs from "dayjs";
import { z } from "zod";
import {
  ANIME_REGIONS,
  ANIME_SEASONS,
  BROADCAST_STATUSES,
  BROADCAST_WEEKDAYS,
} from "./catalog";
import {
  EPISODE_NUMBER_MAX_LENGTH,
  EPISODE_SUMMARY_MAX_LENGTH,
  EPISODE_TITLE_MAX_LENGTH,
  EPISODE_TYPES,
} from "./episode";

const CATEGORY_CODE_PATTERN = /^[a-z0-9-]+$/;
const INTEGER_PATTERN = /^\d+$/;
const ISO_DATE_PATTERN = /^\d{4}-\d{2}-\d{2}$/;

export const SORT_ORDER_MAX = 99999;
export const ANIME_ALIASES_MAX = 20;
export const ANIME_ALIAS_MAX_LENGTH = 120;
export const ANIME_TAGS_MAX = 20;
export const ANIME_YEAR_MIN = 1900;
export const ANIME_YEAR_MAX = 2100;
export const ANIME_TOTAL_EPISODES_MAX = 9999;

const sortOrderFieldSchema = z
  .string()
  .trim()
  .refine(
    (value) =>
      value === "" ||
      (INTEGER_PATTERN.test(value) && Number(value) <= SORT_ORDER_MAX),
    { message: `排序权重须为 0~${SORT_ORDER_MAX} 的整数` },
  );

function optionalIsoDateFieldSchema(message: string) {
  return z.string().refine(
    (value) => {
      if (!value) return true;
      if (!ISO_DATE_PATTERN.test(value)) return false;
      const parsed = dayjs(value);
      return parsed.isValid() && parsed.format("YYYY-MM-DD") === value;
    },
    { message },
  );
}

/** 将表单排序权重文本转为整型值（留空默认 0） */
export function parseSortOrderInput(raw: string): number {
  const trimmed = raw.trim();
  if (!trimmed) return 0;
  return Number.parseInt(trimmed, 10);
}

/** 将表单可选整数文本转为整型或 null */
export function parseOptionalIntInput(raw: string): number | null {
  const trimmed = raw.trim();
  if (!trimmed) return null;
  return Number.parseInt(trimmed, 10);
}

/** 清洗并去重番剧别名列表 */
export function normalizeAnimeAliases(aliases: string[]): string[] {
  const seen = new Set<string>();
  const result: string[] = [];
  for (const item of aliases) {
    const trimmed = item.trim();
    if (!trimmed || seen.has(trimmed)) continue;
    seen.add(trimmed);
    result.push(trimmed);
  }
  return result;
}

export const categoryFormSchema = z.object({
  code: z
    .string()
    .trim()
    .min(1, "请输入分类编码")
    .max(32, "分类编码不能超过 32 个字符")
    .regex(CATEGORY_CODE_PATTERN, "编码仅支持小写字母、数字和连字符"),
  name: z
    .string()
    .trim()
    .min(1, "请输入分类名称")
    .max(32, "分类名称不能超过 32 个字符"),
  sortOrder: sortOrderFieldSchema,
});

export const tagFormSchema = z.object({
  name: z
    .string()
    .trim()
    .min(1, "请输入标签名称")
    .max(32, "标签名称不能超过 32 个字符"),
  featured: z.boolean(),
  sortOrder: sortOrderFieldSchema,
});

export const animeFormSchema = z.object({
  title: z
    .string()
    .trim()
    .min(1, "请输入番剧中文标题")
    .max(120, "标题不能超过 120 个字符"),
  originalTitle: z.string().trim().max(120, "原名不能超过 120 个字符"),
  aliases: z
    .array(
      z
        .string()
        .trim()
        .min(1, "别名不能为空")
        .max(ANIME_ALIAS_MAX_LENGTH, "单条别名不能超过 120 个字符"),
    )
    .max(ANIME_ALIASES_MAX, `别名最多支持 ${ANIME_ALIASES_MAX} 条`),
  summary: z.string().max(2000, "简介不能超过 2000 个字符"),
  categoryId: z.string().min(1, "请选择所属主分类"),
  tagIds: z
    .array(z.string().min(1))
    .max(ANIME_TAGS_MAX, `最多关联 ${ANIME_TAGS_MAX} 个标签`),
  studio: z.string().trim().max(64, "制作公司不能超过 64 个字符"),
  region: z.union([z.literal(""), z.enum(ANIME_REGIONS)]),
  releaseDate: optionalIsoDateFieldSchema("首播日期格式无效"),
  releaseYear: z
    .string()
    .trim()
    .refine(
      (value) =>
        value === "" ||
        (INTEGER_PATTERN.test(value) &&
          Number(value) >= ANIME_YEAR_MIN &&
          Number(value) <= ANIME_YEAR_MAX),
      { message: `首播年份须为 ${ANIME_YEAR_MIN}~${ANIME_YEAR_MAX} 的整数` },
    ),
  releaseSeason: z.union([z.literal(""), z.enum(ANIME_SEASONS)]),
  broadcastWeekday: z.union([z.literal(""), z.enum(BROADCAST_WEEKDAYS)]),
  totalEpisodes: z
    .string()
    .trim()
    .refine(
      (value) =>
        value === "" ||
        (INTEGER_PATTERN.test(value) &&
          Number(value) >= 1 &&
          Number(value) <= ANIME_TOTAL_EPISODES_MAX),
      { message: `总集数须为 1~${ANIME_TOTAL_EPISODES_MAX} 的整数` },
    ),
  broadcastStatus: z.enum(BROADCAST_STATUSES),
});

export const episodeFormSchema = z.object({
  episodeType: z.enum(EPISODE_TYPES),
  episodeNumber: z
    .string()
    .trim()
    .min(1, "请输入分集编号")
    .max(
      EPISODE_NUMBER_MAX_LENGTH,
      `分集编号不能超过 ${EPISODE_NUMBER_MAX_LENGTH} 个字符`,
    ),
  title: z
    .string()
    .trim()
    .max(
      EPISODE_TITLE_MAX_LENGTH,
      `分集标题不能超过 ${EPISODE_TITLE_MAX_LENGTH} 个字符`,
    ),
  originalTitle: z
    .string()
    .trim()
    .max(
      EPISODE_TITLE_MAX_LENGTH,
      `分集原名不能超过 ${EPISODE_TITLE_MAX_LENGTH} 个字符`,
    ),
  summary: z
    .string()
    .max(
      EPISODE_SUMMARY_MAX_LENGTH,
      `分集简介不能超过 ${EPISODE_SUMMARY_MAX_LENGTH} 个字符`,
    ),
  airDate: optionalIsoDateFieldSchema("首播日期格式无效"),
  sortOrder: sortOrderFieldSchema,
});

export type CategoryFormValues = z.infer<typeof categoryFormSchema>;
export type TagFormValues = z.infer<typeof tagFormSchema>;
export type AnimeFormValues = z.infer<typeof animeFormSchema>;
export type EpisodeFormValues = z.infer<typeof episodeFormSchema>;
