import type {
  AnimeCategoryRef,
  AnimeRegion,
  AnimeSeason,
  AnimeTagRef,
  BroadcastStatus,
  BroadcastWeekday,
} from "../anime/catalog";
import type { HttpClient } from "../core/http";

export const ANIME_RANKING_TYPES = [
  "HOT",
  "AIRING",
  "SCORE",
  "FAVORITE",
  "DANMAKU",
] as const;
export type AnimeRankingType = (typeof ANIME_RANKING_TYPES)[number];

export const ANIME_RANKING_TYPE_LABELS: Record<AnimeRankingType, string> = {
  HOT: "综合热度",
  AIRING: "连载新番",
  SCORE: "高分口碑",
  FAVORITE: "热门收藏",
  DANMAKU: "热议弹幕",
};

export interface AnimeRankingItem {
  rank: number;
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
  hotScore: number;
}

export interface AnimeRanking {
  type: AnimeRankingType;
  categoryId: string | null;
  updatedAt: string;
  items: AnimeRankingItem[];
}

export interface AnimeRankingQuery {
  type?: AnimeRankingType;
  categoryId?: string;
  limit?: number;
}

export interface RankingCacheEvictResult {
  cacheVersion: string;
  evictedAt: string;
}

/** 创建跨端共享的公开番剧排行榜查询客户端 */
export function createWebRankingApi(http: HttpClient) {
  return {
    getAnimeRanking(query: AnimeRankingQuery = {}) {
      return http.get<AnimeRanking>("/rankings/animes", {
        params: {
          type: query.type || undefined,
          categoryId: query.categoryId || undefined,
          limit: query.limit,
        },
      });
    },
  };
}

/** 创建管理端排行榜缓存运维客户端 */
export function createAdminRankingApi(http: HttpClient) {
  return {
    evictRankingCache() {
      return http.delete<RankingCacheEvictResult>(
        "/admin/rankings/animes/cache",
      );
    },
  };
}
