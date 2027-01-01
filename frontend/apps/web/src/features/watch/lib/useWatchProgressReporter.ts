import { useQueryClient } from "@tanstack/react-query";
import type {
  AnimeInteractionOverview,
  EpisodeWatchProgress,
} from "@yozora/shared";
import { useCallback, useEffect, useRef } from "react";
import { webWatchApi } from "@/lib/client";

const HEARTBEAT_INTERVAL_MS = 15_000;
const MIN_DELTA_SECONDS = 2;

export interface UseWatchProgressReporterOptions {
  episodeId: string | undefined;
  accountId: string | null;
  enabled: boolean;
  durationSeconds: number;
}

export interface WatchProgressReporter {
  /** 播放中持续调用（内置 15 秒心跳节流，仅在产生有效进度后触发） */
  reportTick: (currentTimeSeconds: number) => void;
  /** 暂停、拖拽、切集、播完或切后台时立即收尾上报 */
  flush: (
    currentTimeSeconds?: number,
    options?: { force?: boolean; markCompleted?: boolean },
  ) => void;
  /** 标记用户已主动拖拽或播放，解锁收尾上报（避免未开播将原进度覆写为 0） */
  markUserActivity: (currentTimeSeconds: number) => void;
}

/** 分集观看进度节流上报与收尾落库 Hook（同步回写 TanStack Query 缓存） */
export function useWatchProgressReporter({
  episodeId,
  accountId,
  enabled,
  durationSeconds,
}: UseWatchProgressReporterOptions): WatchProgressReporter {
  const queryClient = useQueryClient();

  const hasActivityRef = useRef(false);
  const latestSecondsRef = useRef(0);
  const lastReportedSecondsRef = useRef<number | null>(null);
  const lastReportAtRef = useRef(0);
  const inFlightRef = useRef(false);

  const syncProgressCaches = useCallback(
    (saved: EpisodeWatchProgress, targetAccountId: string) => {
      queryClient.setQueryData<EpisodeWatchProgress | null>(
        ["web", "watch", "episode-progress", saved.episodeId, targetAccountId],
        saved,
      );

      queryClient.setQueryData<EpisodeWatchProgress[]>(
        ["web", "watch", "progresses", saved.animeId, targetAccountId],
        (prev) => {
          if (!prev) return [saved];
          const rest = prev.filter(
            (item) => item.episodeId !== saved.episodeId,
          );
          return [saved, ...rest];
        },
      );

      queryClient.setQueryData<AnimeInteractionOverview>(
        ["web", "interaction", "overview", saved.animeId, targetAccountId],
        (prev) => {
          if (!prev) return prev;
          return {
            ...prev,
            lastWatched: {
              episodeId: saved.episodeId,
              progressSeconds: saved.progressSeconds,
              durationSeconds: saved.durationSeconds,
              completed: saved.completed,
              watchedAt: saved.watchedAt,
            },
          };
        },
      );
    },
    [queryClient],
  );

  const sendProgress = useCallback(
    (
      targetEpisodeId: string,
      targetAccountId: string,
      seconds: number,
      force: boolean,
    ) => {
      const normalized = Math.max(0, Math.floor(seconds));
      if (!force) {
        if (inFlightRef.current) return;
        if (
          lastReportedSecondsRef.current !== null &&
          normalized === lastReportedSecondsRef.current
        ) {
          return;
        }
      }

      lastReportedSecondsRef.current = normalized;
      lastReportAtRef.current = Date.now();
      inFlightRef.current = true;

      void webWatchApi
        .reportProgress(targetEpisodeId, normalized)
        .then((saved) => {
          syncProgressCaches(saved, targetAccountId);
        })
        .catch(() => {
          // 进度心跳失败静默忽略，等待下次心跳或收尾重试
        })
        .finally(() => {
          inFlightRef.current = false;
        });
    },
    [syncProgressCaches],
  );

  const markUserActivity = useCallback((currentTimeSeconds: number) => {
    if (!Number.isFinite(currentTimeSeconds)) return;
    const sec = Math.max(0, Math.floor(currentTimeSeconds));
    latestSecondsRef.current = sec;
    if (sec >= 1) {
      hasActivityRef.current = true;
    }
  }, []);

  const reportTick = useCallback(
    (currentTimeSeconds: number) => {
      if (!enabled || !episodeId || !accountId) return;
      if (!Number.isFinite(currentTimeSeconds)) return;

      const sec = Math.max(0, Math.floor(currentTimeSeconds));
      latestSecondsRef.current = sec;
      if (sec >= 1) {
        hasActivityRef.current = true;
      }
      if (!hasActivityRef.current) return;

      const now = Date.now();
      const elapsed = now - lastReportAtRef.current;
      const delta =
        lastReportedSecondsRef.current === null
          ? sec
          : Math.abs(sec - lastReportedSecondsRef.current);

      if (elapsed >= HEARTBEAT_INTERVAL_MS && delta >= MIN_DELTA_SECONDS) {
        sendProgress(episodeId, accountId, sec, false);
      }
    },
    [accountId, enabled, episodeId, sendProgress],
  );

  const flush = useCallback(
    (
      currentTimeSeconds?: number,
      options?: { force?: boolean; markCompleted?: boolean },
    ) => {
      if (!enabled || !episodeId || !accountId) return;
      if (
        currentTimeSeconds !== undefined &&
        Number.isFinite(currentTimeSeconds)
      ) {
        latestSecondsRef.current = Math.max(0, Math.floor(currentTimeSeconds));
      }

      const targetSeconds = options?.markCompleted
        ? Math.max(latestSecondsRef.current, durationSeconds)
        : latestSecondsRef.current;

      if (options?.markCompleted && targetSeconds > 0) {
        hasActivityRef.current = true;
      }
      if (!hasActivityRef.current) return;

      sendProgress(
        episodeId,
        accountId,
        targetSeconds,
        Boolean(options?.force || options?.markCompleted),
      );
    },
    [accountId, durationSeconds, enabled, episodeId, sendProgress],
  );

  // 页面切后台或关闭前兜底上报一次当前进度
  useEffect(() => {
    if (!enabled || !episodeId || !accountId) return;

    const handleVisibilityChange = () => {
      if (document.visibilityState === "hidden") {
        flush(undefined, { force: true });
      }
    };
    const handlePageHide = () => {
      flush(undefined, { force: true });
    };

    document.addEventListener("visibilitychange", handleVisibilityChange);
    window.addEventListener("pagehide", handlePageHide);
    return () => {
      document.removeEventListener("visibilitychange", handleVisibilityChange);
      window.removeEventListener("pagehide", handlePageHide);
    };
  }, [accountId, enabled, episodeId, flush]);

  // 切换分集或卸载组件时，先对上一分集做一次收尾上报，再重置追踪状态
  useEffect(() => {
    const capturedEpisodeId = episodeId;
    const capturedAccountId = accountId;
    const capturedEnabled = enabled;

    return () => {
      if (
        capturedEnabled &&
        capturedEpisodeId &&
        capturedAccountId &&
        hasActivityRef.current &&
        latestSecondsRef.current !== lastReportedSecondsRef.current
      ) {
        sendProgress(
          capturedEpisodeId,
          capturedAccountId,
          latestSecondsRef.current,
          true,
        );
      }

      hasActivityRef.current = false;
      latestSecondsRef.current = 0;
      lastReportedSecondsRef.current = null;
      lastReportAtRef.current = 0;
      inFlightRef.current = false;
    };
  }, [accountId, enabled, episodeId, sendProgress]);

  return {
    reportTick,
    flush,
    markUserActivity,
  };
}
