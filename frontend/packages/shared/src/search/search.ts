import type { HttpClient } from "../core/http";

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
