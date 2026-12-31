import type { HttpClient } from "../core/http";
import type { PageParams, PageResult } from "../core/protocol";
import type { EpisodeType } from "./episode";

export const EPISODE_VIDEO_STATUSES = [
  "PROCESSING",
  "READY",
  "FAILED",
] as const;
export type EpisodeVideoStatus = (typeof EPISODE_VIDEO_STATUSES)[number];

export const EPISODE_VIDEO_STATUS_LABELS: Record<EpisodeVideoStatus, string> = {
  PROCESSING: "转码中",
  READY: "已就绪",
  FAILED: "转码失败",
};

export interface VideoVariant {
  label: string;
  width: number;
  height: number;
  videoBitrateKbps: number;
  audioBitrateKbps: number;
  playlistUrl: string;
}

export interface PublicEpisodePlaySource {
  episodeId: string;
  animeId: string;
  durationSeconds: number;
  sourceWidth: number;
  sourceHeight: number;
  masterPlaylistUrl: string;
  variants: VideoVariant[];
}

export interface AdminEpisodeVideoSummary {
  id: string;
  animeId: string;
  animeTitle: string;
  episodeId: string;
  episodeType: EpisodeType;
  episodeNumber: string;
  episodeTitle: string | null;
  sourceFileId: string;
  attemptCount: number;
  status: EpisodeVideoStatus;
  active: boolean;
  durationSeconds: number | null;
  errorMessage: string | null;
  finishedAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface AdminEpisodeVideoVersion {
  id: string;
  episodeId: string;
  sourceFileId: string;
  attemptCount: number;
  status: EpisodeVideoStatus;
  active: boolean;
  durationSeconds: number | null;
  sourceWidth: number | null;
  sourceHeight: number | null;
  masterPlaylistUrl: string | null;
  variants: VideoVariant[];
  errorMessage: string | null;
  finishedAt: string | null;
  replacedAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface AdminEpisodeVideoPageQuery extends PageParams {
  status?: EpisodeVideoStatus;
  animeId?: string;
  episodeId?: string;
}

export interface CreateEpisodeVideoResult {
  videoId: string;
}

/** 创建 C 端分集公开播放源接口客户端（供用户端播放页复用） */
export function createPublicEpisodeVideoApi(client: HttpClient) {
  return {
    getPlaySource(episodeId: string): Promise<PublicEpisodePlaySource> {
      return client.get<PublicEpisodePlaySource>(
        `/episodes/${episodeId}/play`,
        { skipAuth: true },
      );
    },
  };
}

/** 创建管理端分集视频转码列表与版本治理接口客户端 */
export function createAdminEpisodeVideoApi(client: HttpClient) {
  return {
    pageVideos(
      query: AdminEpisodeVideoPageQuery,
    ): Promise<PageResult<AdminEpisodeVideoSummary>> {
      return client.get<PageResult<AdminEpisodeVideoSummary>>(
        "/admin/episodes/videos",
        {
          params: {
            page: query.page ?? 1,
            size: query.size ?? 20,
            ...(query.status ? { status: query.status } : {}),
            ...(query.animeId?.trim() ? { animeId: query.animeId.trim() } : {}),
            ...(query.episodeId?.trim()
              ? { episodeId: query.episodeId.trim() }
              : {}),
          },
        },
      );
    },
    listEpisodeVideos(episodeId: string): Promise<AdminEpisodeVideoVersion[]> {
      return client.get<AdminEpisodeVideoVersion[]>(
        `/admin/episodes/${episodeId}/videos`,
      );
    },
    createEpisodeVideo(
      episodeId: string,
      sourceFileId: string,
    ): Promise<CreateEpisodeVideoResult> {
      return client.post<CreateEpisodeVideoResult>(
        `/admin/episodes/${episodeId}/videos`,
        { sourceFileId },
      );
    },
    retryEpisodeVideo(episodeId: string, videoId: string): Promise<void> {
      return client.post<void>(
        `/admin/episodes/${episodeId}/videos/${videoId}/retry`,
      );
    },
    activateEpisodeVideo(episodeId: string, videoId: string): Promise<void> {
      return client.put<void>(
        `/admin/episodes/${episodeId}/videos/${videoId}/activate`,
      );
    },
    clearActiveEpisodeVideo(episodeId: string): Promise<void> {
      return client.delete<void>(`/admin/episodes/${episodeId}/active-video`);
    },
    deleteEpisodeVideo(episodeId: string, videoId: string): Promise<void> {
      return client.delete<void>(
        `/admin/episodes/${episodeId}/videos/${videoId}`,
      );
    },
  };
}
