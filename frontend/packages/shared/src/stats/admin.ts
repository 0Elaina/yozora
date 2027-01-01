import type { HttpClient } from "../core/http";

export interface DailyCountPoint {
  date: string;
  count: number;
}

export interface UserStats {
  totalUsers: number;
  activeUsers: number;
  bannedUsers: number;
  disabledUsers: number;
  todayNewUsers: number;
  rangeNewUsers: number;
  days: number;
  dailyRegistrations: DailyCountPoint[];
}

export interface AnimeStats {
  totalAnimes: number;
  publishedAnimes: number;
  draftAnimes: number;
  offlineAnimes: number;
  airingAnimes: number;
  totalEpisodes: number;
  publishedEpisodes: number;
  playableEpisodes: number;
  processingVideos: number;
  failedVideos: number;
  totalCategories: number;
  totalTags: number;
  linkedExternalAnimes: number;
  failedExternalSyncs: number;
}

export interface FileStats {
  availableFiles: number;
  boundFiles: number;
  imageFiles: number;
  videoFiles: number;
  totalAvailableBytes: number;
  totalBoundBytes: number;
}

export interface InteractionDailyTrend {
  date: string;
  danmakuCount: number;
  reviewCount: number;
  commentCount: number;
}

export interface InteractionStats {
  totalFavorites: number;
  normalDanmakus: number;
  hiddenDanmakus: number;
  normalReviews: number;
  blockedReviews: number;
  normalComments: number;
  blockedComments: number;
  days: number;
  dailyTrends: InteractionDailyTrend[];
}

/** 创建管理端四领域概览统计只读客户端 */
export function createAdminStatsApi(http: HttpClient) {
  return {
    getUserStats(days = 7) {
      return http.get<UserStats>("/admin/users/stats", { params: { days } });
    },

    getAnimeStats() {
      return http.get<AnimeStats>("/admin/animes/stats");
    },

    getFileStats() {
      return http.get<FileStats>("/admin/files/stats");
    },

    getInteractionStats(days = 7) {
      return http.get<InteractionStats>("/admin/interactions/stats", {
        params: { days },
      });
    },
  };
}
