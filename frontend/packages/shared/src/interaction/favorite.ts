import type { AnimeSeason, BroadcastStatus } from "../anime/catalog";
import type { HttpClient } from "../core/http";
import type { PageParams, PageResult } from "../core/protocol";
import type { ReviewStatus } from "./review";

export interface UserFavoriteItem {
  animeId: string;
  title: string;
  originalTitle: string | null;
  coverUrl: string | null;
  releaseYear: number | null;
  releaseSeason: AnimeSeason | null;
  totalEpisodes: number | null;
  publishedEpisodeCount: number;
  broadcastStatus: BroadcastStatus;
  available: boolean;
  favoritedAt: string;
}

export interface AnimeLastWatchedSnapshot {
  episodeId: string;
  progressSeconds: number;
  durationSeconds: number;
  completed: boolean;
  watchedAt: string;
}

export interface MyAnimeReviewSummary {
  id: string;
  animeId: string;
  score: number;
  content: string | null;
  likeCount: number;
  status: ReviewStatus;
  createdAt: string;
  updatedAt: string;
}

export interface AnimeInteractionOverview {
  animeId: string;
  favoriteCount: number;
  danmakuCount: number;
  ratingCount: number;
  averageScore: number | null;
  commentCount: number;
  favorited: boolean | null;
  lastWatched: AnimeLastWatchedSnapshot | null;
  myReview: MyAnimeReviewSummary | null;
}

/** 创建 C 端番剧收藏与详情页互动概览接口客户端 */
export function createWebFavoriteApi(http: HttpClient) {
  return {
    addFavorite(animeId: string): Promise<void> {
      return http.put<void>(`/favorites/${animeId}`);
    },

    removeFavorite(animeId: string): Promise<void> {
      return http.delete<void>(`/favorites/${animeId}`);
    },

    pageFavorites(
      query: PageParams = {},
    ): Promise<PageResult<UserFavoriteItem>> {
      return http.get<PageResult<UserFavoriteItem>>("/favorites", {
        params: {
          page: query.page ?? 1,
          size: query.size ?? 20,
        },
      });
    },

    getAnimeInteractionOverview(
      animeId: string,
    ): Promise<AnimeInteractionOverview> {
      return http.get<AnimeInteractionOverview>(
        `/interactions/animes/${animeId}`,
      );
    },
  };
}
