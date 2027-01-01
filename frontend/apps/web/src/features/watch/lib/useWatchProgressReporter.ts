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

/** 每次分集播放独享的状态包 */
interface EpisodeProgressTracker {
  readonly visitKey: string;
  readonly episodeId: string;
  readonly accountId: string;
  readonly sessionEpoch: number;
  hasActivity: boolean;
  latestSeconds: number;
  lastConfirmedSeconds: number | null;
  lastAttemptAt: number;
}

interface QueuedReportTask {
  tracker: EpisodeProgressTracker;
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

/** 分集观看进度上报 Hook（按会话串行保序 + 按分集合并最新断点，避免切集乱序覆盖最近观看） */
export function useWatchProgressReporter({
  episodeId,
  accountId,
  enabled,
  durationSeconds,
}: UseWatchProgressReporterOptions): WatchProgressReporter {
  const queryClient = useQueryClient();
  const trackerRef = useRef<EpisodeProgressTracker | null>(null);
  const visitSeqRef = useRef(0);
  const queueRef = useRef<Map<string, QueuedReportTask>>(new Map());
  const drainingRef = useRef(false);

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

  // 按插入顺序（FIFO）单飞串行发送，保证上一集的收尾上报严格先于下一集到达后端
  const drainQueue = useCallback(() => {
    if (drainingRef.current) return;

    while (queueRef.current.size > 0) {
      const nextEntry = queueRef.current.entries().next();
      if (nextEntry.done) return;
      const [key, task] = nextEntry.value;
      queueRef.current.delete(key);

      const { tracker, seconds, force } = task;
      if (!isMatchingActiveSession(tracker.accountId, tracker.sessionEpoch)) {
        continue;
      }
      if (
        !force &&
        tracker.lastConfirmedSeconds !== null &&
        seconds === tracker.lastConfirmedSeconds
      ) {
        continue;
      }

      drainingRef.current = true;
      tracker.lastAttemptAt = Date.now();

      void webWatchApi
        .reportProgress(tracker.episodeId, seconds)
        .then((saved) => {
          tracker.lastConfirmedSeconds = saved.progressSeconds;
          syncProgressCaches(saved, tracker.accountId, tracker.sessionEpoch);
        })
        .catch(() => {
          // 失败时不写入已确认秒数，后续心跳或切集收尾会自动重试
        })
        .finally(() => {
          drainingRef.current = false;
          drainQueue();
        });
      return;
    }
  }, [syncProgressCaches]);

  const enqueueOnTracker = useCallback(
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

      // 同一次分集访问只保留最新待发断点，且维持其在 FIFO 队列中的先后位置
      const existing = queueRef.current.get(tracker.visitKey);
      queueRef.current.set(tracker.visitKey, {
        tracker,
        seconds: normalized,
        force: force || Boolean(existing?.force),
      });

      drainQueue();
    },
    [drainQueue],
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
        enqueueOnTracker(tracker, sec, false);
      }
    },
    [enqueueOnTracker],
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

      enqueueOnTracker(
        tracker,
        targetSeconds,
        Boolean(options?.force || options?.markCompleted),
      );
    },
    [durationSeconds, enqueueOnTracker],
  );

  // 为当前分集与会话建立独立追踪器；切集或卸载时把上一集收尾排在下一集之前，跨账号切换直接丢弃
  useEffect(() => {
    if (!enabled || !episodeId || !accountId) {
      trackerRef.current = null;
      return;
    }

    visitSeqRef.current += 1;
    const sessionEpoch = webAuthStore.getState().sessionEpoch;
    const tracker: EpisodeProgressTracker = {
      visitKey: `${sessionEpoch}:${visitSeqRef.current}`,
      episodeId,
      accountId,
      sessionEpoch,
      hasActivity: false,
      latestSeconds: 0,
      lastConfirmedSeconds: null,
      lastAttemptAt: 0,
    };
    trackerRef.current = tracker;

    const handleVisibilityChange = () => {
      if (document.visibilityState === "hidden" && tracker.hasActivity) {
        enqueueOnTracker(tracker, tracker.latestSeconds, true);
      }
    };
    const handlePageHide = () => {
      if (tracker.hasActivity) {
        enqueueOnTracker(tracker, tracker.latestSeconds, true);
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
        enqueueOnTracker(tracker, tracker.latestSeconds, true);
      }
    };
  }, [accountId, enabled, enqueueOnTracker, episodeId]);

  return {
    reportTick,
    flush,
    markUserActivity,
  };
}
