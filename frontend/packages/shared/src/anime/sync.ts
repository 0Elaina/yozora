import type { HttpClient } from "../core/http";
import type { PageParams, PageResult } from "../core/protocol";
import type {
  AnimeRegion,
  AnimeSeason,
  BroadcastStatus,
  BroadcastWeekday,
} from "./catalog";
import type { EpisodeType } from "./episode";

export const EXTERNAL_SOURCES = ["BANGUMI"] as const;
export type ExternalSource = (typeof EXTERNAL_SOURCES)[number];

export const EXTERNAL_SOURCE_LABELS: Record<ExternalSource, string> = {
  BANGUMI: "Bangumi",
};

export const EXTERNAL_SYNC_STATUSES = ["SUCCEEDED", "FAILED"] as const;
export type ExternalSyncStatus = (typeof EXTERNAL_SYNC_STATUSES)[number];

export const EXTERNAL_SYNC_STATUS_LABELS: Record<ExternalSyncStatus, string> = {
  SUCCEEDED: "成功",
  FAILED: "失败",
};

export const SYNC_MODES = ["FILL_MISSING", "OVERWRITE_METADATA"] as const;
export type SyncMode = (typeof SYNC_MODES)[number];

export const SYNC_MODE_LABELS: Record<SyncMode, string> = {
  FILL_MISSING: "仅补缺字段",
  OVERWRITE_METADATA: "覆写元数据",
};

export interface ExternalAnimeCandidate {
  externalId: string;
  title: string;
  originalTitle: string | null;
  summary: string | null;
  coverUrl: string | null;
  platform: string | null;
  releaseDate: string | null;
  broadcastWeekday: BroadcastWeekday | null;
  totalEpisodes: number | null;
  externalScore: number | null;
  externalUrl: string | null;
  imported: boolean;
  localAnimeId: string | null;
}

export interface ExternalCalendarDay {
  weekday: BroadcastWeekday;
  items: ExternalAnimeCandidate[];
}

export interface ExternalEpisodePreview {
  externalEpisodeId: string;
  episodeType: EpisodeType;
  episodeNumber: string;
  title: string | null;
  originalTitle: string | null;
  airDate: string | null;
  sortOrder: number;
}

export interface ExternalAnimePreview {
  source: ExternalSource;
  externalId: string;
  externalUrl: string | null;
  title: string;
  originalTitle: string | null;
  aliases: string[];
  summary: string | null;
  coverUrl: string | null;
  platform: string | null;
  suggestedCategoryCode: string | null;
  studio: string | null;
  region: AnimeRegion | null;
  releaseDate: string | null;
  releaseYear: number | null;
  releaseSeason: AnimeSeason | null;
  broadcastWeekday: BroadcastWeekday | null;
  totalEpisodes: number | null;
  broadcastStatus: BroadcastStatus;
  externalTags: string[];
  matchedLocalTags: string[];
  imported: boolean;
  localAnimeId: string | null;
  episodeCount: number;
  episodes: ExternalEpisodePreview[];
}

export interface AnimeSyncResult {
  animeId: string;
  source: ExternalSource;
  externalId: string;
  title: string;
  created: boolean;
  episodesAdded: number;
  episodesUpdated: number;
  coverImported: boolean;
  warning: string | null;
}

export interface AnimeExternalMapping {
  id: string;
  animeId: string;
  source: ExternalSource;
  externalId: string;
  externalUrl: string | null;
  autoSyncEnabled: boolean;
  lastSyncStatus: ExternalSyncStatus | null;
  lastSyncError: string | null;
  lastSyncedAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface ExternalAnimeSearchQuery extends PageParams {
  source?: ExternalSource;
  keyword: string;
}

export interface ImportExternalAnimeParams {
  source?: ExternalSource;
  externalId: string;
  categoryId?: string | null;
  syncEpisodes?: boolean;
  autoCreateTags?: boolean;
  autoSyncEnabled?: boolean;
}

export interface SaveExternalMappingParams {
  source?: ExternalSource;
  externalId: string;
  externalUrl?: string | null;
  autoSyncEnabled?: boolean;
}

export interface UpdateExternalAutoSyncParams {
  source?: ExternalSource;
  externalId: string;
  autoSyncEnabled: boolean;
}

export interface SyncAnimeParams {
  source?: ExternalSource;
  syncMode?: SyncMode;
  syncEpisodes?: boolean;
  replaceCover?: boolean;
}

export const MAX_EXTERNAL_SEARCH_PAGE = 100;

const EXTERNAL_QUERY_TIMEOUT_MS = 30_000;
const EXTERNAL_SYNC_TIMEOUT_MS = 60_000;

/** 创建管理端番剧外源同步与映射管理接口客户端 */
export function createAdminAnimeSyncApi(client: HttpClient) {
  return {
    search(
      query: ExternalAnimeSearchQuery,
      signal?: AbortSignal,
    ): Promise<PageResult<ExternalAnimeCandidate>> {
      return client.get<PageResult<ExternalAnimeCandidate>>(
        "/admin/anime-sync/search",
        {
          signal,
          timeout: EXTERNAL_QUERY_TIMEOUT_MS,
          params: {
            source: query.source ?? "BANGUMI",
            keyword: query.keyword.trim(),
            page: query.page ?? 1,
            size: query.size ?? 20,
          },
        },
      );
    },
    getCalendar(
      source: ExternalSource = "BANGUMI",
      signal?: AbortSignal,
    ): Promise<ExternalCalendarDay[]> {
      return client.get<ExternalCalendarDay[]>("/admin/anime-sync/calendar", {
        signal,
        timeout: EXTERNAL_QUERY_TIMEOUT_MS,
        params: { source },
      });
    },
    preview(
      externalId: string,
      source: ExternalSource = "BANGUMI",
      signal?: AbortSignal,
    ): Promise<ExternalAnimePreview> {
      return client.get<ExternalAnimePreview>("/admin/anime-sync/preview", {
        signal,
        timeout: EXTERNAL_QUERY_TIMEOUT_MS,
        params: { source, externalId: externalId.trim() },
      });
    },
    importAnime(
      params: ImportExternalAnimeParams,
      signal?: AbortSignal,
    ): Promise<AnimeSyncResult> {
      return client.post<AnimeSyncResult>(
        "/admin/anime-sync/import",
        {
          source: params.source ?? "BANGUMI",
          externalId: params.externalId.trim(),
          ...(params.categoryId ? { categoryId: params.categoryId } : {}),
          syncEpisodes: params.syncEpisodes ?? true,
          autoCreateTags: params.autoCreateTags ?? false,
          autoSyncEnabled: params.autoSyncEnabled ?? true,
        },
        { signal, timeout: EXTERNAL_SYNC_TIMEOUT_MS },
      );
    },
    getMapping(
      animeId: string,
      source: ExternalSource = "BANGUMI",
    ): Promise<AnimeExternalMapping> {
      return client.get<AnimeExternalMapping>(
        `/admin/animes/${animeId}/external-mapping`,
        { params: { source } },
      );
    },
    saveMapping(
      animeId: string,
      params: SaveExternalMappingParams,
    ): Promise<AnimeExternalMapping> {
      const cleanedUrl = params.externalUrl?.trim();
      return client.put<AnimeExternalMapping>(
        `/admin/animes/${animeId}/external-mapping`,
        {
          source: params.source ?? "BANGUMI",
          externalId: params.externalId.trim(),
          ...(cleanedUrl ? { externalUrl: cleanedUrl } : {}),
          autoSyncEnabled: params.autoSyncEnabled ?? true,
        },
      );
    },
    updateAutoSync(
      animeId: string,
      params: UpdateExternalAutoSyncParams,
    ): Promise<AnimeExternalMapping> {
      return client.put<AnimeExternalMapping>(
        `/admin/animes/${animeId}/external-mapping/auto-sync`,
        {
          source: params.source ?? "BANGUMI",
          externalId: params.externalId.trim(),
          autoSyncEnabled: params.autoSyncEnabled,
        },
      );
    },
    deleteMapping(
      animeId: string,
      source: ExternalSource = "BANGUMI",
    ): Promise<void> {
      return client.delete<void>(`/admin/animes/${animeId}/external-mapping`, {
        params: { source },
      });
    },
    syncAnime(
      animeId: string,
      params: SyncAnimeParams = {},
    ): Promise<AnimeSyncResult> {
      const syncMode = params.syncMode ?? "FILL_MISSING";
      return client.post<AnimeSyncResult>(
        `/admin/animes/${animeId}/sync`,
        {
          source: params.source ?? "BANGUMI",
          syncMode,
          syncEpisodes: params.syncEpisodes ?? true,
          replaceCover:
            syncMode === "OVERWRITE_METADATA"
              ? Boolean(params.replaceCover)
              : false,
        },
        { timeout: EXTERNAL_SYNC_TIMEOUT_MS },
      );
    },
  };
}
