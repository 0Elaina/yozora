import { useQueryClient } from "@tanstack/react-query";
import type {
  AnimeInteractionOverview,
  EpisodeWatchProgress,
} from "@yozora/shared";
import { useCallback, useEffect, useRef } from "react";
import { webAuthStore, webWatchApi } from "@/lib/client";

const HEARTBEAT_INTERVAL_MS = 15_000;
const MIN_DELTA_SECONDS = 2;

export interface UseWatchProgressReporterOptions {
  episodeId: string | undefined;
  accountId: string | null;
  enabled: boolean;
  durationSeconds: number;
}

export interface WatchProgressReporter {
  /** 播放中持续调用（内置 15 秒心跳节流，仅在用户实际播放或跳转后生效） */
  reportTick: (currentTimeSeconds: number) => void;
  /** 暂停、拖拽、切集、播完或切后台时立即收尾上报 */
  flush: (
    currentTimeSeconds?: number,
    options?: { force?: boolean; markCompleted?: boolean },
  ) => void;
  /** 由真实播放或用户主动跳转触发，解锁本集进度上报 */
  markUserActivity: (currentTimeSeconds: number) => void;
}

interface PendingReport {
  seconds: number;
  force: boolean;
}

/** 每次分集播放独享的状态包，避免上一集迟到响应干扰下一集队列 */
interface EpisodeProgressTracker {
  readonly episodeId: string;
  readonly accountId: string;
  readonly sessionEpoch: number;
  hasActivity: boolean;
  latestSeconds: number;
  lastConfirmedSeconds: number | null;
  lastAttemptAt: number;
  inFlight: boolean;
  pending: PendingReport | null;
}

function isMatchingActiveSession(
  targetAccountId: string,
  targetEpoch: number,
): boolean {
  const state = webAuthStore.getState();
  return (
    state.status === "authenticated" &&
    state.account?.id === targetAccountId &&
    state.sessionEpoch === targetEpoch
  );
}

/** 分集观看进度节流上报与收尾落库 Hook（按分集隔离队列、会话纪元围栏与时间戳防回退） */
export function useWatchProgressReporter({
  episodeId,
  accountId,
  enabled,
  durationSeconds,
}: UseWatchProgressReporterOptions): WatchProgressReporter {
  const queryClient = useQueryClient();
  const trackerRef = useRef<EpisodeProgressTracker | null>(null);

  const syncProgressCaches = useCallback(
    (
      saved: EpisodeWatchProgress,
      targetAccountId: string,
      targetEpoch: number,
    ) => {
      if (!isMatchingActiveSession(targetAccountId, targetEpoch)) return;

      queryClient.setQueryData<EpisodeWatchProgress | null>(
        ["web", "watch", "episode-progress", saved.episodeId, targetAccountId],
        (prev) => {
          if (prev && prev.watchedAt > saved.watchedAt) return prev;
          return saved;
        },
      );

      queryClient.setQueryData<EpisodeWatchProgress[]>(
        ["web", "watch", "progresses", saved.animeId, targetAccountId],
        (prev) => {
          if (!prev) return [saved];
          const existing = prev.find(
            (item) => item.episodeId === saved.episodeId,
          );
          if (existing && existing.watchedAt > saved.watchedAt) {
            return prev;
          }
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
          if (
            prev.lastWatched &&
            prev.lastWatched.watchedAt > saved.watchedAt
          ) {
            return prev;
          }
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

  const dispatchOnTracker = useCallback(
    (tracker: EpisodeProgressTracker, seconds: number, force: boolean) => {
      if (!isMatchingActiveSession(tracker.accountId, tracker.sessionEpoch)) {
        return;
      }

      const normalized = Math.max(0, Math.floor(seconds));
      if (
        !force &&
        tracker.lastConfirmedSeconds !== null &&
        normalized === tracker.lastConfirmedSeconds
      ) {
        return;
      }

      if (tracker.inFlight) {
        tracker.pending = {
          seconds: normalized,
          force: force || Boolean(tracker.pending?.force),
        };
        return;
      }

      tracker.lastAttemptAt = Date.now();
      tracker.inFlight = true;

      void webWatchApi
        .reportProgress(tracker.episodeId, normalized)
        .then((saved) => {
          tracker.lastConfirmedSeconds = saved.progressSeconds;
          syncProgressCaches(saved, tracker.accountId, tracker.sessionEpoch);
        })
        .catch(() => {
          // 失败时不写入已确认秒数，后续心跳或切集收尾会自动重试
        })
        .finally(() => {
          tracker.inFlight = false;
          const queued = tracker.pending;
          tracker.pending = null;
          if (
            queued &&
            isMatchingActiveSession(tracker.accountId, tracker.sessionEpoch)
          ) {
            dispatchOnTracker(tracker, queued.seconds, queued.force);
          }
        });
    },
    [syncProgressCaches],
  );

  const markUserActivity = useCallback((currentTimeSeconds: number) => {
    const tracker = trackerRef.current;
    if (!tracker || !Number.isFinite(currentTimeSeconds)) return;
    tracker.latestSeconds = Math.max(0, Math.floor(currentTimeSeconds));
    tracker.hasActivity = true;
  }, []);

  const reportTick = useCallback(
    (currentTimeSeconds: number) => {
      const tracker = trackerRef.current;
      if (!tracker || !Number.isFinite(currentTimeSeconds)) return;

      const sec = Math.max(0, Math.floor(currentTimeSeconds));
      tracker.latestSeconds = sec;
      // 仅在真实播放或用户主动跳转开启活动标记后才心跳上报，避免自动恢复断点误写历史
      if (!tracker.hasActivity || sec < 1) return;

      const now = Date.now();
      const elapsed = now - tracker.lastAttemptAt;
      const delta =
        tracker.lastConfirmedSeconds === null
          ? sec
          : Math.abs(sec - tracker.lastConfirmedSeconds);

      if (elapsed >= HEARTBEAT_INTERVAL_MS && delta >= MIN_DELTA_SECONDS) {
        dispatchOnTracker(tracker, sec, false);
      }
    },
    [dispatchOnTracker],
  );

  const flush = useCallback(
    (
      currentTimeSeconds?: number,
      options?: { force?: boolean; markCompleted?: boolean },
    ) => {
      const tracker = trackerRef.current;
      if (!tracker) return;

      if (
        currentTimeSeconds !== undefined &&
        Number.isFinite(currentTimeSeconds)
      ) {
        tracker.latestSeconds = Math.max(0, Math.floor(currentTimeSeconds));
      }

      const targetSeconds = options?.markCompleted
        ? Math.max(tracker.latestSeconds, durationSeconds)
        : tracker.latestSeconds;

      if (options?.markCompleted && targetSeconds > 0) {
        tracker.hasActivity = true;
      }
      if (!tracker.hasActivity) return;

      dispatchOnTracker(
        tracker,
        targetSeconds,
        Boolean(options?.force || options?.markCompleted),
      );
    },
    [dispatchOnTracker, durationSeconds],
  );

  // 为当前分集与会话建立独立追踪器；切集或卸载时串行排入原追踪器收尾，跨账号切换直接丢弃
  useEffect(() => {
    if (!enabled || !episodeId || !accountId) {
      trackerRef.current = null;
      return;
    }

    const tracker: EpisodeProgressTracker = {
      episodeId,
      accountId,
      sessionEpoch: webAuthStore.getState().sessionEpoch,
      hasActivity: false,
      latestSeconds: 0,
      lastConfirmedSeconds: null,
      lastAttemptAt: 0,
      inFlight: false,
      pending: null,
    };
    trackerRef.current = tracker;

    const handleVisibilityChange = () => {
      if (document.visibilityState === "hidden" && tracker.hasActivity) {
        dispatchOnTracker(tracker, tracker.latestSeconds, true);
      }
    };
    const handlePageHide = () => {
      if (tracker.hasActivity) {
        dispatchOnTracker(tracker, tracker.latestSeconds, true);
      }
    };

    document.addEventListener("visibilitychange", handleVisibilityChange);
    window.addEventListener("pagehide", handlePageHide);

    return () => {
      document.removeEventListener("visibilitychange", handleVisibilityChange);
      window.removeEventListener("pagehide", handlePageHide);

      if (trackerRef.current === tracker) {
        trackerRef.current = null;
      }

      if (
        tracker.hasActivity &&
        tracker.latestSeconds !== tracker.lastConfirmedSeconds &&
        isMatchingActiveSession(tracker.accountId, tracker.sessionEpoch)
      ) {
        dispatchOnTracker(tracker, tracker.latestSeconds, true);
      }
    };
  }, [accountId, dispatchOnTracker, enabled, episodeId]);

  return {
    reportTick,
    flush,
    markUserActivity,
  };
}
