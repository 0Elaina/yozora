import type {
  AnimeCategoryRef,
  AnimeRegion,
  AnimeSeason,
  AnimeTagRef,
  BroadcastStatus,
  BroadcastWeekday,
} from "../anime/catalog";
import type { HttpClient } from "../core/http";
import type { PageParams, PageResult } from "../core/protocol";

export const REINDEX_TASK_STATUSES = [
  "IDLE",
  "RUNNING",
  "SUCCEEDED",
  "FAILED",
] as const;
export type ReindexTaskStatus = (typeof REINDEX_TASK_STATUSES)[number];

export const REINDEX_TASK_STATUS_LABELS: Record<ReindexTaskStatus, string> = {
  IDLE: "空闲",
  RUNNING: "重建中",
  SUCCEEDED: "已完成",
  FAILED: "失败",
};

export const MANUAL_SYNC_BATCH_LIMIT = 100;

export const ANIME_SEARCH_SORTS = [
  "RELEVANCE",
  "HOT",
  "SCORE",
  "LATEST",
  "NEWEST",
] as const;
export type AnimeSearchSort = (typeof ANIME_SEARCH_SORTS)[number];

export const ANIME_SEARCH_SORT_LABELS: Record<AnimeSearchSort, string> = {
  RELEVANCE: "相关度",
  HOT: "综合热度",
  SCORE: "最高评分",
  LATEST: "最近首播",
  NEWEST: "最新上架",
};

export const ANIME_SEARCH_TAG_MAX = 10;

export interface ReindexTaskState {
  taskId: string | null;
  status: ReindexTaskStatus;
  targetIndex: string | null;
  indexedCount: number;
  windowReplayedCount: number;
  startedAt: string | null;
  finishedAt: string | null;
  errorMessage: string | null;
}

export interface SearchIndexStatus {
  alias: string;
  activeIndices: string[];
  documentCount: number;
  lastReindex: ReindexTaskState | null;
}

export interface ReindexTriggerResult {
  taskId: string;
  status: ReindexTaskStatus;
  startedAt: string;
}

export interface ManualSyncResult {
  requestedCount: number;
  upsertedCount: number;
  deletedCount: number;
}

export interface AnimeSearchHighlight {
  title: string | null;
  originalTitle: string | null;
  alias: string | null;
  studio: string | null;
  summary: string | null;
}

export interface AnimeSearchItem {
  id: string;
  title: string;
  originalTitle: string | null;
  coverUrl: string | null;
  category: AnimeCategoryRef | null;
  tags: AnimeTagRef[];
  region: AnimeRegion | null;
  releaseYear: number | null;
  releaseSeason: AnimeSeason | null;
  broadcastWeekday: BroadcastWeekday | null;
  totalEpisodes: number | null;
  publishedEpisodeCount: number;
  broadcastStatus: BroadcastStatus | null;
  favoriteCount: number;
  danmakuCount: number;
  ratingCount: number;
  averageScore: number | null;
  commentCount: number;
  highlights: AnimeSearchHighlight | null;
}

export interface AnimeSearchQuery extends PageParams {
  keyword?: string;
  categoryId?: string;
  tagIds?: string[];
  year?: number;
  season?: AnimeSeason;
  region?: AnimeRegion;
  broadcastStatus?: BroadcastStatus;
  sort?: AnimeSearchSort;
}

export interface AnimeSuggestion {
  id: string;
  title: string;
  originalTitle: string | null;
  coverUrl: string | null;
  releaseYear: number | null;
  categoryName: string | null;
  averageScore: number | null;
}

export interface HighlightSegment {
  text: string;
  highlighted: boolean;
}

const HTML_ENTITY_MAP: Record<string, string> = {
  "&amp;": "&",
  "&lt;": "<",
  "&gt;": ">",
  "&quot;": '"',
  "&#39;": "'",
  "&#x27;": "'",
  "&#x2F;": "/",
  "&#47;": "/",
};

function decodeHtmlEntities(raw: string): string {
  return raw.replace(
    /&(?:amp|lt|gt|quot|#39|#x27|#x2F|#47);/g,
    (entity) => HTML_ENTITY_MAP[entity] ?? entity,
  );
}

/** 将 ES 安全转义后的 `<mark>...</mark>` 高亮片段解析为纯文本段落，避免使用 dangerouslySetInnerHTML */
export function parseHighlightSegments(fragment: string): HighlightSegment[] {
  if (!fragment) return [];
  const segments: HighlightSegment[] = [];
  const pattern = /<mark>([\s\S]*?)<\/mark>/g;
  let cursor = 0;

  for (const match of fragment.matchAll(pattern)) {
    const start = match.index ?? 0;
    if (start > cursor) {
      segments.push({
        text: decodeHtmlEntities(fragment.slice(cursor, start)),
        highlighted: false,
      });
    }
    const inner = match[1] ?? "";
    if (inner) {
      segments.push({
        text: decodeHtmlEntities(inner),
        highlighted: true,
      });
    }
    cursor = start + match[0].length;
  }

  if (cursor < fragment.length) {
    segments.push({
      text: decodeHtmlEntities(fragment.slice(cursor)),
      highlighted: false,
    });
  }

  return segments;
}

/** 创建 C 端番剧全文搜索与实时标题联想客户端 */
export function createWebSearchApi(http: HttpClient) {
  return {
    searchAnimes(query: AnimeSearchQuery = {}) {
      const keyword = query.keyword?.trim();
      return http.get<PageResult<AnimeSearchItem>>("/search/animes", {
        params: {
          page: query.page ?? 1,
          size: query.size ?? 20,
          keyword: keyword || undefined,
          categoryId: query.categoryId || undefined,
          tagIds:
            query.tagIds && query.tagIds.length > 0 ? query.tagIds : undefined,
          year: query.year,
          season: query.season || undefined,
          region: query.region || undefined,
          broadcastStatus: query.broadcastStatus || undefined,
          sort: query.sort || undefined,
        },
      });
    },

    suggestAnimes(keyword: string, limit = 8) {
      return http.get<AnimeSuggestion[]>("/search/animes/suggestions", {
        params: {
          keyword: keyword.trim(),
          limit,
        },
      });
    },
  };
}

/** 创建管理端番剧 ES 索引运维接口客户端 */
export function createAdminSearchApi(http: HttpClient) {
  return {
    getIndexStatus() {
      return http.get<SearchIndexStatus>("/admin/search/animes/status");
    },

    triggerReindex() {
      return http.post<ReindexTriggerResult>("/admin/search/animes/reindex");
    },

    syncAnimes(animeIds: string[]) {
      return http.post<ManualSyncResult>("/admin/search/animes/sync", {
        animeIds,
      });
    },
  };
}
