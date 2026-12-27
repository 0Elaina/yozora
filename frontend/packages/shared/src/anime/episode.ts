import type { HttpClient } from "../core/http";
import type { ManageablePublishStatus, PublishStatus } from "./catalog";

export const EPISODE_TYPES = ["MAIN", "SP", "PV"] as const;
export type EpisodeType = (typeof EPISODE_TYPES)[number];

export const EPISODE_TYPE_LABELS: Record<EpisodeType, string> = {
  MAIN: "正片",
  SP: "特别篇",
  PV: "预告",
};

export const EPISODE_NUMBER_MAX_LENGTH = 16;
export const EPISODE_TITLE_MAX_LENGTH = 120;
export const EPISODE_SUMMARY_MAX_LENGTH = 1000;
export const EPISODE_BATCH_MAX = 100;
export const EPISODE_REORDER_MAX = 200;
export const EPISODE_SORT_STEP = 10;
const EPISODE_SORT_MAX = 99999;

export interface PublicEpisodeItem {
  id: string;
  episodeType: EpisodeType;
  episodeNumber: string;
  title: string | null;
  airDate: string | null;
  durationSeconds: number | null;
  playable: boolean;
  sortOrder: number;
}

export interface PublicEpisodeDetail {
  id: string;
  animeId: string;
  episodeType: EpisodeType;
  episodeNumber: string;
  title: string | null;
  originalTitle: string | null;
  summary: string | null;
  airDate: string | null;
  durationSeconds: number | null;
  playable: boolean;
  sortOrder: number;
}

export interface AdminEpisodeListItem {
  id: string;
  animeId: string;
  episodeType: EpisodeType;
  episodeNumber: string;
  title: string | null;
  originalTitle: string | null;
  airDate: string | null;
  durationSeconds: number | null;
  activeVideoId: string | null;
  hasProcessingVideo: boolean;
  sortOrder: number;
  publishStatus: PublishStatus;
  createdAt: string;
  updatedAt: string;
}

export interface AdminEpisodeDetail extends AdminEpisodeListItem {
  summary: string | null;
}

export interface AdminEpisodeListQuery {
  episodeType?: EpisodeType;
  publishStatus?: PublishStatus;
  keyword?: string;
}

export interface SaveEpisodeParams {
  episodeType: EpisodeType;
  episodeNumber: string;
  title?: string | null;
  originalTitle?: string | null;
  summary?: string | null;
  airDate?: string | null;
  sortOrder?: number | null;
}

export interface SkippedEpisodeItem {
  episodeType: EpisodeType;
  episodeNumber: string;
}

export interface BatchCreateEpisodesResult {
  createdCount: number;
  skippedItems: SkippedEpisodeItem[];
}

export interface EpisodeReorderItem {
  episodeId: string;
  sortOrder: number;
}

export interface RangeBatchEpisodeOptions {
  episodeType: EpisodeType;
  start: number;
  end: number;
  padTwoDigits?: boolean;
  titleTemplate?: string;
}

export interface ParsedBatchEpisodeLines {
  items: SaveEpisodeParams[];
  duplicateCount: number;
  invalidLines: string[];
}

/** 按序号区间生成批量新增分集载荷 */
export function buildRangeBatchEpisodes(
  options: RangeBatchEpisodeOptions,
): SaveEpisodeParams[] {
  const {
    episodeType,
    start,
    end,
    padTwoDigits = false,
    titleTemplate,
  } = options;
  if (
    !Number.isInteger(start) ||
    !Number.isInteger(end) ||
    start < 1 ||
    end < start ||
    end - start + 1 > EPISODE_BATCH_MAX
  ) {
    return [];
  }

  const trimmedTemplate = titleTemplate?.trim() ?? "";
  const items: SaveEpisodeParams[] = [];

  for (let current = start; current <= end; current++) {
    const numberText = padTwoDigits
      ? String(current).padStart(2, "0")
      : String(current);
    const title = trimmedTemplate
      ? trimmedTemplate
          .replaceAll("{n}", numberText)
          .slice(0, EPISODE_TITLE_MAX_LENGTH)
      : null;
    items.push({
      episodeType,
      episodeNumber: numberText,
      title,
    });
  }

  return items;
}

/** 解析按行粘贴的分集文本（支持「编号」或「编号 | 标题」/ 制表符分隔） */
export function parseBatchEpisodeLines(
  raw: string,
  episodeType: EpisodeType,
): ParsedBatchEpisodeLines {
  const lines = raw
    .split(/\r?\n/)
    .map((line) => line.trim())
    .filter((line) => line.length > 0);

  const seen = new Set<string>();
  const items: SaveEpisodeParams[] = [];
  const invalidLines: string[] = [];
  let duplicateCount = 0;

  for (const line of lines) {
    const pipeIndex = line.indexOf("|");
    const tabIndex = line.indexOf("\t");
    const splitIndex =
      pipeIndex >= 0 ? pipeIndex : tabIndex >= 0 ? tabIndex : -1;

    const episodeNumber =
      splitIndex >= 0 ? line.slice(0, splitIndex).trim() : line;
    const rawTitle = splitIndex >= 0 ? line.slice(splitIndex + 1).trim() : "";

    if (
      !episodeNumber ||
      episodeNumber.length > EPISODE_NUMBER_MAX_LENGTH ||
      rawTitle.length > EPISODE_TITLE_MAX_LENGTH
    ) {
      invalidLines.push(line);
      continue;
    }

    const dedupeKey = episodeNumber.toLowerCase();
    if (seen.has(dedupeKey)) {
      duplicateCount += 1;
      continue;
    }

    seen.add(dedupeKey);
    items.push({
      episodeType,
      episodeNumber,
      title: rawTitle || null,
    });
  }

  return { items, duplicateCount, invalidLines };
}

/** 按新顺序计算权重并只返回实际发生变化的排序项（默认步长 10） */
export function computeEpisodeReorderDiff(
  ordered: ReadonlyArray<{ id: string; sortOrder: number }>,
  step = EPISODE_SORT_STEP,
): EpisodeReorderItem[] {
  if (ordered.length === 0) return [];
  const effectiveStep = ordered.length * step <= EPISODE_SORT_MAX ? step : 1;
  const changes: EpisodeReorderItem[] = [];

  for (let index = 0; index < ordered.length; index++) {
    const item = ordered[index];
    if (!item) continue;
    const targetSortOrder = Math.min(
      (index + 1) * effectiveStep,
      EPISODE_SORT_MAX,
    );
    if (item.sortOrder !== targetSortOrder) {
      changes.push({
        episodeId: item.id,
        sortOrder: targetSortOrder,
      });
    }
  }

  return changes;
}

/** C 端番剧分集公开查询客户端 */
export function createWebEpisodeApi(http: HttpClient) {
  return {
    listEpisodes(animeId: string, episodeType?: EpisodeType) {
      return http.get<PublicEpisodeItem[]>(`/animes/${animeId}/episodes`, {
        params: episodeType ? { episodeType } : undefined,
      });
    },

    getEpisodeDetail(episodeId: string) {
      return http.get<PublicEpisodeDetail>(`/episodes/${episodeId}`);
    },
  };
}

/** 管理端番剧分集维护客户端 */
export function createAdminEpisodeApi(http: HttpClient) {
  return {
    listEpisodes(animeId: string, query: AdminEpisodeListQuery = {}) {
      return http.get<AdminEpisodeListItem[]>(
        `/admin/animes/${animeId}/episodes`,
        { params: query },
      );
    },

    getEpisodeDetail(episodeId: string) {
      return http.get<AdminEpisodeDetail>(`/admin/episodes/${episodeId}`);
    },

    createEpisode(animeId: string, params: SaveEpisodeParams) {
      return http.post<string>(`/admin/animes/${animeId}/episodes`, params);
    },

    batchCreateEpisodes(animeId: string, items: SaveEpisodeParams[]) {
      return http.post<BatchCreateEpisodesResult>(
        `/admin/animes/${animeId}/episodes/batch`,
        { items },
      );
    },

    updateEpisode(episodeId: string, params: SaveEpisodeParams) {
      return http.put<void>(`/admin/episodes/${episodeId}`, params);
    },

    reorderEpisodes(animeId: string, items: EpisodeReorderItem[]) {
      return http.put<void>(`/admin/animes/${animeId}/episodes/reorder`, {
        items,
      });
    },

    updatePublishStatus(
      episodeId: string,
      publishStatus: ManageablePublishStatus,
    ) {
      return http.put<void>(`/admin/episodes/${episodeId}/publish-status`, {
        publishStatus,
      });
    },

    batchUpdatePublishStatus(
      episodeIds: string[],
      publishStatus: ManageablePublishStatus,
    ) {
      return http.put<void>("/admin/episodes/batch-publish-status", {
        episodeIds,
        publishStatus,
      });
    },

    deleteEpisode(episodeId: string) {
      return http.delete<void>(`/admin/episodes/${episodeId}`);
    },

    batchDeleteEpisodes(episodeIds: string[]) {
      return http.post<void>("/admin/episodes/batch-delete", { episodeIds });
    },
  };
}
