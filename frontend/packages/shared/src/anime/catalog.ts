import type { HttpClient } from "../core/http";
import type { PageParams, PageResult } from "../core/protocol";

export const PUBLISH_STATUSES = ["DRAFT", "PUBLISHED", "OFFLINE"] as const;
export type PublishStatus = (typeof PUBLISH_STATUSES)[number];
export type ManageablePublishStatus = "PUBLISHED" | "OFFLINE";

export const PUBLISH_STATUS_LABELS: Record<PublishStatus, string> = {
  DRAFT: "草稿",
  PUBLISHED: "已上架",
  OFFLINE: "已下架",
};

export const BROADCAST_STATUSES = ["UPCOMING", "AIRING", "FINISHED"] as const;
export type BroadcastStatus = (typeof BROADCAST_STATUSES)[number];

export const BROADCAST_STATUS_LABELS: Record<BroadcastStatus, string> = {
  UPCOMING: "即将开播",
  AIRING: "连载中",
  FINISHED: "已完结",
};

export const ANIME_REGIONS = ["JAPAN", "CHINA", "WESTERN", "OTHER"] as const;
export type AnimeRegion = (typeof ANIME_REGIONS)[number];

export const ANIME_REGION_LABELS: Record<AnimeRegion, string> = {
  JAPAN: "日本",
  CHINA: "中国",
  WESTERN: "欧美",
  OTHER: "其他",
};

export const ANIME_SEASONS = ["WINTER", "SPRING", "SUMMER", "AUTUMN"] as const;
export type AnimeSeason = (typeof ANIME_SEASONS)[number];

export const ANIME_SEASON_LABELS: Record<AnimeSeason, string> = {
  WINTER: "冬季",
  SPRING: "春季",
  SUMMER: "夏季",
  AUTUMN: "秋季",
};

export const BROADCAST_WEEKDAYS = [
  "MONDAY",
  "TUESDAY",
  "WEDNESDAY",
  "THURSDAY",
  "FRIDAY",
  "SATURDAY",
  "SUNDAY",
] as const;
export type BroadcastWeekday = (typeof BROADCAST_WEEKDAYS)[number];

export const BROADCAST_WEEKDAY_LABELS: Record<BroadcastWeekday, string> = {
  MONDAY: "周一",
  TUESDAY: "周二",
  WEDNESDAY: "周三",
  THURSDAY: "周四",
  FRIDAY: "周五",
  SATURDAY: "周六",
  SUNDAY: "周日",
};

export type PublicAnimeSort = "LATEST" | "NEWEST";

export interface AnimeCategoryRef {
  id: string;
  code: string;
  name: string;
}

export interface AnimeTagRef {
  id: string;
  name: string;
}

export interface PublicAnimeItem {
  id: string;
  title: string;
  originalTitle: string | null;
  coverUrl: string | null;
  category: AnimeCategoryRef;
  tags: AnimeTagRef[];
  region: AnimeRegion | null;
  releaseYear: number | null;
  releaseSeason: AnimeSeason | null;
  broadcastWeekday: BroadcastWeekday | null;
  totalEpisodes: number | null;
  publishedEpisodeCount: number;
  broadcastStatus: BroadcastStatus;
}

export interface PublicAnimeDetail extends PublicAnimeItem {
  aliases: string[];
  summary: string | null;
  bannerUrl: string | null;
  studio: string | null;
  releaseDate: string | null;
  createdAt: string;
}

export interface AnimeCalendarGroup {
  weekday: BroadcastWeekday;
  items: PublicAnimeItem[];
}

export interface PublicAnimePageQuery extends PageParams {
  categoryId?: string;
  tagIds?: string[];
  year?: number;
  season?: AnimeSeason;
  region?: AnimeRegion;
  broadcastStatus?: BroadcastStatus;
  sort?: PublicAnimeSort;
}

export interface AdminAnimeListItem {
  id: string;
  title: string;
  originalTitle: string | null;
  coverUrl: string | null;
  category: AnimeCategoryRef;
  tags: AnimeTagRef[];
  region: AnimeRegion | null;
  releaseYear: number | null;
  releaseSeason: AnimeSeason | null;
  totalEpisodes: number | null;
  broadcastStatus: BroadcastStatus;
  publishStatus: PublishStatus;
  createdAt: string;
  updatedAt: string;
}

export interface AdminAnimeDetail extends AdminAnimeListItem {
  aliases: string[];
  summary: string | null;
  coverFileId: string | null;
  bannerFileId: string | null;
  bannerUrl: string | null;
  studio: string | null;
  releaseDate: string | null;
  broadcastWeekday: BroadcastWeekday | null;
}

export interface AdminAnimePageQuery extends PageParams {
  categoryId?: string;
  publishStatus?: PublishStatus;
  broadcastStatus?: BroadcastStatus;
  region?: AnimeRegion;
  year?: number;
  season?: AnimeSeason;
  keyword?: string;
}

export interface SaveAnimeParams {
  title: string;
  originalTitle?: string | null;
  aliases?: string[];
  summary?: string | null;
  categoryId: string;
  tagIds?: string[];
  coverFileId?: string | null;
  bannerFileId?: string | null;
  studio?: string | null;
  region?: AnimeRegion | null;
  releaseDate?: string | null;
  releaseYear?: number | null;
  releaseSeason?: AnimeSeason | null;
  broadcastWeekday?: BroadcastWeekday | null;
  totalEpisodes?: number | null;
  broadcastStatus: BroadcastStatus;
}

/** 创建 C 端公开番剧目录、日历与详情查询客户端 */
export function createWebAnimeApi(client: HttpClient) {
  return {
    pageAnimes(
      query: PublicAnimePageQuery,
    ): Promise<PageResult<PublicAnimeItem>> {
      return client.get<PageResult<PublicAnimeItem>>("/animes", {
        params: {
          page: query.page ?? 1,
          size: query.size ?? 20,
          ...(query.categoryId ? { categoryId: query.categoryId } : {}),
          ...(query.tagIds && query.tagIds.length > 0
            ? { tagIds: query.tagIds }
            : {}),
          ...(query.year !== undefined ? { year: query.year } : {}),
          ...(query.season ? { season: query.season } : {}),
          ...(query.region ? { region: query.region } : {}),
          ...(query.broadcastStatus
            ? { broadcastStatus: query.broadcastStatus }
            : {}),
          ...(query.sort ? { sort: query.sort } : {}),
        },
      });
    },
    getCalendar(): Promise<AnimeCalendarGroup[]> {
      return client.get<AnimeCalendarGroup[]>("/animes/calendar");
    },
    getAnimeDetail(animeId: string): Promise<PublicAnimeDetail> {
      return client.get<PublicAnimeDetail>(`/animes/${animeId}`);
    },
  };
}

/** 创建管理端番剧目录分页、新增编辑与上下架删除客户端 */
export function createAdminAnimeApi(client: HttpClient) {
  return {
    pageAnimes(
      query: AdminAnimePageQuery,
    ): Promise<PageResult<AdminAnimeListItem>> {
      return client.get<PageResult<AdminAnimeListItem>>("/admin/animes", {
        params: {
          page: query.page ?? 1,
          size: query.size ?? 20,
          ...(query.categoryId ? { categoryId: query.categoryId } : {}),
          ...(query.publishStatus
            ? { publishStatus: query.publishStatus }
            : {}),
          ...(query.broadcastStatus
            ? { broadcastStatus: query.broadcastStatus }
            : {}),
          ...(query.region ? { region: query.region } : {}),
          ...(query.year !== undefined ? { year: query.year } : {}),
          ...(query.season ? { season: query.season } : {}),
          ...(query.keyword?.trim() ? { keyword: query.keyword.trim() } : {}),
        },
      });
    },
    getAnimeDetail(animeId: string): Promise<AdminAnimeDetail> {
      return client.get<AdminAnimeDetail>(`/admin/animes/${animeId}`);
    },
    createAnime(params: SaveAnimeParams): Promise<string> {
      return client.post<string>("/admin/animes", params);
    },
    updateAnime(animeId: string, params: SaveAnimeParams): Promise<void> {
      return client.put<void>(`/admin/animes/${animeId}`, params);
    },
    updatePublishStatus(
      animeId: string,
      publishStatus: ManageablePublishStatus,
    ): Promise<void> {
      return client.put<void>(`/admin/animes/${animeId}/publish-status`, {
        publishStatus,
      });
    },
    batchUpdatePublishStatus(
      animeIds: string[],
      publishStatus: ManageablePublishStatus,
    ): Promise<void> {
      return client.put<void>("/admin/animes/batch-publish-status", {
        animeIds,
        publishStatus,
      });
    },
    deleteAnime(animeId: string): Promise<void> {
      return client.delete<void>(`/admin/animes/${animeId}`);
    },
    batchDeleteAnimes(animeIds: string[]): Promise<void> {
      return client.post<void>("/admin/animes/batch-delete", { animeIds });
    },
  };
}
