import type { EpisodeType } from "../anime/episode";
import type { HttpClient } from "../core/http";
import type { PageParams, PageResult } from "../core/protocol";

export const DANMAKU_MODES = ["SCROLL", "TOP", "BOTTOM"] as const;
export type DanmakuMode = (typeof DANMAKU_MODES)[number];

export const DANMAKU_MODE_LABELS: Record<DanmakuMode, string> = {
  SCROLL: "滚动",
  TOP: "顶部",
  BOTTOM: "底部",
};

export const DANMAKU_STATUSES = ["NORMAL", "HIDDEN", "DELETED"] as const;
export type DanmakuStatus = (typeof DANMAKU_STATUSES)[number];

export const MODERABLE_DANMAKU_STATUSES = ["NORMAL", "HIDDEN"] as const;
export type ModerableDanmakuStatus =
  (typeof MODERABLE_DANMAKU_STATUSES)[number];

export const DANMAKU_STATUS_LABELS: Record<DanmakuStatus, string> = {
  NORMAL: "正常",
  HIDDEN: "已隐藏",
  DELETED: "已删除",
};

export const DANMAKU_CONTENT_MAX_LENGTH = 100;
export const DANMAKU_DEFAULT_COLOR = "#FFFFFF";
export const DANMAKU_HEX_COLOR_PATTERN = /^#[0-9A-Fa-f]{6}$/;

export interface PublicDanmakuItem {
  id: string;
  timeMs: number;
  mode: DanmakuMode;
  color: string;
  content: string;
  mine: boolean;
  createdAt: string;
}

export interface SendDanmakuParams {
  timeMs: number;
  mode?: DanmakuMode;
  color?: string;
  content: string;
}

/** 创建 C 端分集弹幕拉取、发送与本人弹幕删除接口客户端 */
export function createWebDanmakuApi(http: HttpClient) {
  return {
    listEpisodeDanmakus(episodeId: string): Promise<PublicDanmakuItem[]> {
      return http.get<PublicDanmakuItem[]>(`/danmakus/episodes/${episodeId}`);
    },

    sendDanmaku(
      episodeId: string,
      params: SendDanmakuParams,
    ): Promise<PublicDanmakuItem> {
      const timeMs = Number.isFinite(params.timeMs)
        ? Math.max(0, Math.round(params.timeMs))
        : 0;
      const color = (params.color ?? DANMAKU_DEFAULT_COLOR).toUpperCase();
      return http.post<PublicDanmakuItem>(`/danmakus/episodes/${episodeId}`, {
        timeMs,
        mode: params.mode ?? "SCROLL",
        color,
        content: params.content.trim(),
      });
    },

    deleteDanmaku(danmakuId: string): Promise<void> {
      return http.delete<void>(`/danmakus/${danmakuId}`);
    },
  };
}

export interface AdminDanmakuItem {
  id: string;
  animeId: string;
  animeTitle: string | null;
  episodeId: string;
  episodeType: EpisodeType | null;
  episodeNumber: string | null;
  episodeTitle: string | null;
  userId: string;
  username: string | null;
  nickname: string | null;
  timeMs: number;
  mode: DanmakuMode;
  color: string;
  content: string;
  status: ModerableDanmakuStatus;
  createdAt: string;
  updatedAt: string;
}

export interface AdminDanmakuPageQuery extends PageParams {
  animeId?: string;
  episodeId?: string;
  userId?: string;
  status?: ModerableDanmakuStatus;
  keyword?: string;
  createdFrom?: string;
  createdTo?: string;
}

/** 创建管理端弹幕治理接口客户端 */
export function createAdminDanmakuApi(http: HttpClient) {
  return {
    pageDanmakus(query: AdminDanmakuPageQuery = {}) {
      const keyword = query.keyword?.trim();
      return http.get<PageResult<AdminDanmakuItem>>("/admin/danmakus", {
        params: {
          page: query.page,
          size: query.size,
          animeId: query.animeId || undefined,
          episodeId: query.episodeId || undefined,
          userId: query.userId || undefined,
          status: query.status || undefined,
          keyword: keyword || undefined,
          createdFrom: query.createdFrom || undefined,
          createdTo: query.createdTo || undefined,
        },
      });
    },

    updateStatus(danmakuId: string, status: ModerableDanmakuStatus) {
      return http.put<void>(`/admin/danmakus/${danmakuId}/status`, { status });
    },

    batchUpdateStatus(danmakuIds: string[], status: ModerableDanmakuStatus) {
      return http.put<void>("/admin/danmakus/batch-status", {
        danmakuIds,
        status,
      });
    },

    deleteDanmaku(danmakuId: string) {
      return http.delete<void>(`/admin/danmakus/${danmakuId}`);
    },

    batchDeleteDanmakus(danmakuIds: string[]) {
      return http.post<void>("/admin/danmakus/batch-delete", { danmakuIds });
    },
  };
}
