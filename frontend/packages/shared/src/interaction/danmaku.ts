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
