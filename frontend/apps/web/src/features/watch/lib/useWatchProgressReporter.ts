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

/** 分集观看进度节流上报与收尾落库 Hook（带会话纪元围栏、在途合并与时间戳防回退） */
export function useWatchProgressReporter({
  episodeId,
  accountId,
  enabled,
  durationSeconds,
}: UseWatchProgressReporterOptions): WatchProgressReporter {
  const queryClient = useQueryClient();

  const sessionEpochRef = useRef(webAuthStore.getState().sessionEpoch);
  const activeEpisodeRef = useRef<string | undefined>(episodeId);
  const hasActivityRef = useRef(false);
  const latestSecondsRef = useRef(0);
  const lastConfirmedSecondsRef = useRef<number | null>(null);
  const lastAttemptAtRef = useRef(0);
  const inFlightRef = useRef(false);
  const pendingRef = useRef<PendingReport | null>(null);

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

  const dispatchProgress = useCallback(
    (
      targetEpisodeId: string,
      targetAccountId: string,
      targetEpoch: number,
      seconds: number,
      force: boolean,
    ) => {
      if (!isMatchingActiveSession(targetAccountId, targetEpoch)) return;

      const normalized = Math.max(0, Math.floor(seconds));
      if (
        !force &&
        lastConfirmedSecondsRef.current !== null &&
        normalized === lastConfirmedSecondsRef.current
      ) {
        return;
      }

      if (inFlightRef.current) {
        pendingRef.current = {
          seconds: normalized,
          force: force || Boolean(pendingRef.current?.force),
        };
        return;
      }

      lastAttemptAtRef.current = Date.now();
      inFlightRef.current = true;

      void webWatchApi
        .reportProgress(targetEpisodeId, normalized)
        .then((saved) => {
          if (
            activeEpisodeRef.current === targetEpisodeId &&
            sessionEpochRef.current === targetEpoch
          ) {
            lastConfirmedSecondsRef.current = saved.progressSeconds;
          }
          syncProgressCaches(saved, targetAccountId, targetEpoch);
        })
        .catch(() => {
          // 心跳或收尾网络失败时不写入确认秒数，后续心跳或收尾会自动重试
        })
        .finally(() => {
          inFlightRef.current = false;
          const queued = pendingRef.current;
          pendingRef.current = null;
          if (
            queued &&
            activeEpisodeRef.current === targetEpisodeId &&
            sessionEpochRef.current === targetEpoch &&
            isMatchingActiveSession(targetAccountId, targetEpoch)
          ) {
            dispatchProgress(
              targetEpisodeId,
              targetAccountId,
              targetEpoch,
              queued.seconds,
              queued.force,
            );
          }
        });
    },
    [syncProgressCaches],
  );

  const markUserActivity = useCallback((currentTimeSeconds: number) => {
    if (!Number.isFinite(currentTimeSeconds)) return;
    latestSecondsRef.current = Math.max(0, Math.floor(currentTimeSeconds));
    hasActivityRef.current = true;
  }, []);

  const reportTick = useCallback(
    (currentTimeSeconds: number) => {
      if (!enabled || !episodeId || !accountId) return;
      if (!Number.isFinite(currentTimeSeconds)) return;

      const sec = Math.max(0, Math.floor(currentTimeSeconds));
      latestSecondsRef.current = sec;
      // 仅在真实播放或用户主动跳转开启活动标记后才心跳上报，避免自动恢复断点误写历史
      if (!hasActivityRef.current || sec < 1) return;

      const now = Date.now();
      const elapsed = now - lastAttemptAtRef.current;
      const delta =
        lastConfirmedSecondsRef.current === null
          ? sec
          : Math.abs(sec - lastConfirmedSecondsRef.current);

      if (elapsed >= HEARTBEAT_INTERVAL_MS && delta >= MIN_DELTA_SECONDS) {
        dispatchProgress(
          episodeId,
          accountId,
          sessionEpochRef.current,
          sec,
          false,
        );
      }
    },
    [accountId, dispatchProgress, enabled, episodeId],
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

      dispatchProgress(
        episodeId,
        accountId,
        sessionEpochRef.current,
        targetSeconds,
        Boolean(options?.force || options?.markCompleted),
      );
    },
    [accountId, dispatchProgress, durationSeconds, enabled, episodeId],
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

  // 切换分集或卸载组件时，先核验会话归属再对上一分集做收尾上报，跨账号切换直接丢弃旧进度
  useEffect(() => {
    const capturedEpisodeId = episodeId;
    const capturedAccountId = accountId;
    const capturedEnabled = enabled;
    const capturedEpoch = webAuthStore.getState().sessionEpoch;

    sessionEpochRef.current = capturedEpoch;
    activeEpisodeRef.current = capturedEpisodeId;

    return () => {
      if (
        capturedEnabled &&
        capturedEpisodeId &&
        capturedAccountId &&
        hasActivityRef.current &&
        latestSecondsRef.current !== lastConfirmedSecondsRef.current &&
        isMatchingActiveSession(capturedAccountId, capturedEpoch)
      ) {
        // 切集清理直接发收尾请求，不阻塞下一集的 inFlight 状态
        const finalSeconds = Math.max(0, Math.floor(latestSecondsRef.current));
        void webWatchApi
          .reportProgress(capturedEpisodeId, finalSeconds)
          .then((saved) => {
            syncProgressCaches(saved, capturedAccountId, capturedEpoch);
          })
          .catch(() => {});
      }

      hasActivityRef.current = false;
      latestSecondsRef.current = 0;
      lastConfirmedSecondsRef.current = null;
      lastAttemptAtRef.current = 0;
      inFlightRef.current = false;
      pendingRef.current = null;
    };
  }, [accountId, enabled, episodeId, syncProgressCaches]);

  return {
    reportTick,
    flush,
    markUserActivity,
  };
}
