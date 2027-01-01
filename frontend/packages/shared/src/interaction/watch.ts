import type { BroadcastStatus } from "../anime/catalog";
import type { EpisodeType } from "../anime/episode";
import type { HttpClient } from "../core/http";
import type { PageParams, PageResult } from "../core/protocol";

export const WATCH_HISTORY_BATCH_DELETE_MAX = 100;

export interface EpisodeWatchProgress {
  episodeId: string;
  animeId: string;
  progressSeconds: number;
  durationSeconds: number;
  completed: boolean;
  watchedAt: string;
}

export interface WatchHistoryItem {
  animeId: string;
  title: string;
  originalTitle: string | null;
  coverUrl: string | null;
  totalEpisodes: number | null;
  publishedEpisodeCount: number;
  broadcastStatus: BroadcastStatus;
  animeAvailable: boolean;
  episodeId: string;
  episodeType: EpisodeType | null;
  episodeNumber: string | null;
  episodeTitle: string | null;
  episodeAvailable: boolean;
  progressSeconds: number;
  durationSeconds: number;
  completed: boolean;
  watchedAt: string;
}

/** 创建 C 端分集播放进度与观看历史接口客户端 */
export function createWebWatchApi(http: HttpClient) {
  return {
    reportProgress(
      episodeId: string,
      progressSeconds: number,
    ): Promise<EpisodeWatchProgress> {
      const normalized = Number.isFinite(progressSeconds)
        ? Math.max(0, Math.floor(progressSeconds))
        : 0;
      return http.put<EpisodeWatchProgress>(`/watch-progress/${episodeId}`, {
        progressSeconds: normalized,
      });
    },

    async getEpisodeProgress(
      episodeId: string,
    ): Promise<EpisodeWatchProgress | null> {
      const data = await http.get<EpisodeWatchProgress | undefined>(
        `/watch-progress/episodes/${episodeId}`,
      );
      return data ?? null;
    },

    listAnimeProgresses(animeId: string): Promise<EpisodeWatchProgress[]> {
      return http.get<EpisodeWatchProgress[]>(
        `/watch-progress/animes/${animeId}`,
      );
    },

    pageWatchHistories(
      query: PageParams = {},
    ): Promise<PageResult<WatchHistoryItem>> {
      return http.get<PageResult<WatchHistoryItem>>("/watch-histories", {
        params: {
          page: query.page ?? 1,
          size: query.size ?? 20,
        },
      });
    },

    deleteWatchHistory(animeId: string): Promise<void> {
      return http.delete<void>(`/watch-histories/${animeId}`);
    },

    batchDeleteWatchHistories(animeIds: string[]): Promise<void> {
      return http.post<void>("/watch-histories/batch-delete", { animeIds });
    },

    clearWatchHistories(): Promise<void> {
      return http.delete<void>("/watch-histories");
    },
  };
}
