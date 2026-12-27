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

export interface EpisodeReorderPlan {
  targetSortOrders: number[];
  changes: EpisodeReorderItem[];
}

function compareNumericId(left: string, right: string): number {
  if (left.length !== right.length) {
    return left.length - right.length;
  }
  if (left < right) return -1;
  if (left > right) return 1;
  return 0;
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

/** 解析按行粘贴的分集文本（保留原行按最早出现的 Tab 或 | 拆分，再分别去空白校验） */
export function parseBatchEpisodeLines(
  raw: string,
  episodeType: EpisodeType,
): ParsedBatchEpisodeLines {
  const lines = raw.split(/\r?\n/).filter((line) => line.trim().length > 0);

  const seen = new Set<string>();
  const items: SaveEpisodeParams[] = [];
  const invalidLines: string[] = [];
  let duplicateCount = 0;

  for (const rawLine of lines) {
    const pipeIndex = rawLine.indexOf("|");
    const tabIndex = rawLine.indexOf("\t");
    let splitIndex = -1;
    if (pipeIndex >= 0 && tabIndex >= 0) {
      splitIndex = Math.min(pipeIndex, tabIndex);
    } else if (pipeIndex >= 0) {
      splitIndex = pipeIndex;
    } else if (tabIndex >= 0) {
      splitIndex = tabIndex;
    }

    const episodeNumber =
      splitIndex >= 0 ? rawLine.slice(0, splitIndex).trim() : rawLine.trim();
    const rawTitle =
      splitIndex >= 0 ? rawLine.slice(splitIndex + 1).trim() : "";

    if (
      !episodeNumber ||
      episodeNumber.length > EPISODE_NUMBER_MAX_LENGTH ||
      rawTitle.length > EPISODE_TITLE_MAX_LENGTH
    ) {
      invalidLines.push(rawLine.trim());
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

/**
 * 计算分集重排后的目标权重与最小变更集：
 * 优先沿用原列表各位置的权重槽位（保护外源同步分配的 MAIN/SP/PV 分段权重），
 * 仅在相邻同权重且按 ID 升序无法表达目标顺序时局部拉开间距。
 */
export function planEpisodeReorder(
  original: ReadonlyArray<{ id: string; sortOrder: number }>,
  reordered: ReadonlyArray<{ id: string; sortOrder: number }>,
): EpisodeReorderPlan {
  const count = reordered.length;
  if (count === 0) {
    return { targetSortOrders: [], changes: [] };
  }

  const targetSortOrders = original
    .slice(0, count)
    .map((item) => item.sortOrder)
    .sort((a, b) => a - b);

  while (targetSortOrders.length < count) {
    const last = targetSortOrders[targetSortOrders.length - 1] ?? 0;
    targetSortOrders.push(Math.min(last + EPISODE_SORT_STEP, EPISODE_SORT_MAX));
  }

  const minGap = (index: number): number => {
    const current = reordered[index];
    const next = reordered[index + 1];
    if (!current || !next) return 0;
    return compareNumericId(current.id, next.id) < 0 ? 0 : 1;
  };

  for (let i = 0; i < count - 1; i++) {
    const minNext = (targetSortOrders[i] ?? 0) + minGap(i);
    if ((targetSortOrders[i + 1] ?? 0) < minNext) {
      targetSortOrders[i + 1] = minNext;
    }
  }

  if ((targetSortOrders[count - 1] ?? 0) > EPISODE_SORT_MAX) {
    targetSortOrders[count - 1] = EPISODE_SORT_MAX;
    for (let i = count - 2; i >= 0; i--) {
      const maxCurrent = (targetSortOrders[i + 1] ?? 0) - minGap(i);
      if ((targetSortOrders[i] ?? 0) > maxCurrent) {
        targetSortOrders[i] = maxCurrent;
      }
    }
  }

  const changes: EpisodeReorderItem[] = [];
  for (let i = 0; i < count; i++) {
    const item = reordered[i];
    const targetSortOrder = targetSortOrders[i];
    if (!item || targetSortOrder === undefined) continue;
    if (item.sortOrder !== targetSortOrder) {
      changes.push({
        episodeId: item.id,
        sortOrder: targetSortOrder,
      });
    }
  }

  return { targetSortOrders, changes };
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
