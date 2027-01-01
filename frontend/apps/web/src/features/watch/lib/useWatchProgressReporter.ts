import type {
  AnimeInteractionOverview,
  EpisodeWatchProgress,
} from "@yozora/shared";
import { useCallback, useEffect, useRef } from "react";
import { webAuthStore, webQueryClient, webWatchApi } from "@/lib/client";

const HEARTBEAT_INTERVAL_MS = 15_000;
const MIN_DELTA_SECONDS = 2;

export interface UseWatchProgressReporterOptions {
  animeId: string | undefined;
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

/** 单次分集访问独享的追踪状态 */
interface EpisodeProgressTracker {
  readonly scopeKey: string;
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

interface ProgressScopeQueue {
  tasks: Map<string, QueuedReportTask>;
  draining: boolean;
}

/** 按「会话纪元 + 账号 + 番剧」跨组件挂载共享的串行上报队列，保证离开再进入播放页仍严格保序 */
const scopeQueues = new Map<string, ProgressScopeQueue>();
let globalVisitSeq = 0;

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

function syncProgressCaches(
  saved: EpisodeWatchProgress,
  targetAccountId: string,
  targetEpoch: number,
): void {
  if (!isMatchingActiveSession(targetAccountId, targetEpoch)) return;

  webQueryClient.setQueryData<EpisodeWatchProgress | null>(
    ["web", "watch", "episode-progress", saved.episodeId, targetAccountId],
    (prev) => {
      if (prev && prev.watchedAt > saved.watchedAt) return prev;
      return saved;
    },
  );

  webQueryClient.setQueryData<EpisodeWatchProgress[]>(
    ["web", "watch", "progresses", saved.animeId, targetAccountId],
    (prev) => {
      if (!prev) return [saved];
      const existing = prev.find((item) => item.episodeId === saved.episodeId);
      if (existing && existing.watchedAt > saved.watchedAt) {
        return prev;
      }
      const rest = prev.filter((item) => item.episodeId !== saved.episodeId);
      return [saved, ...rest];
    },
  );

  webQueryClient.setQueryData<AnimeInteractionOverview>(
    ["web", "interaction", "overview", saved.animeId, targetAccountId],
    (prev) => {
      if (!prev) return prev;
      if (prev.lastWatched && prev.lastWatched.watchedAt > saved.watchedAt) {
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
}

function drainScopeQueue(scopeKey: string): void {
  const scope = scopeQueues.get(scopeKey);
  if (!scope || scope.draining) return;

  while (scope.tasks.size > 0) {
    const nextEntry = scope.tasks.entries().next();
    if (nextEntry.done) break;
    const [visitKey, task] = nextEntry.value;
    scope.tasks.delete(visitKey);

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

    scope.draining = true;
    tracker.lastAttemptAt = Date.now();

    void webWatchApi
      .reportProgress(tracker.episodeId, seconds)
      .then((saved) => {
        tracker.lastConfirmedSeconds = saved.progressSeconds;
        syncProgressCaches(saved, tracker.accountId, tracker.sessionEpoch);
      })
      .catch(() => {
        // 失败时不写入已确认秒数，后续心跳或收尾会自动重试
      })
      .finally(() => {
        scope.draining = false;
        drainScopeQueue(scopeKey);
      });
    return;
  }

  if (scope.tasks.size === 0 && !scope.draining) {
    scopeQueues.delete(scopeKey);
  }
}

function enqueueOnTracker(
  tracker: EpisodeProgressTracker,
  seconds: number,
  force: boolean,
): void {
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

  let scope = scopeQueues.get(tracker.scopeKey);
  if (!scope) {
    scope = { tasks: new Map(), draining: false };
    scopeQueues.set(tracker.scopeKey, scope);
  }

  // 同一次访问合并最新待发断点，跨集与跨挂载访问严格按 FIFO 顺序串行派发
  const existing = scope.tasks.get(tracker.visitKey);
  scope.tasks.set(tracker.visitKey, {
    tracker,
    seconds: normalized,
    force: force || Boolean(existing?.force),
  });

  drainScopeQueue(tracker.scopeKey);
}

/** 分集观看进度上报 Hook（会话 + 番剧级共享串行队列，保证跨集与返回重进均不乱序） */
export function useWatchProgressReporter({
  animeId,
  episodeId,
  accountId,
  enabled,
  durationSeconds,
}: UseWatchProgressReporterOptions): WatchProgressReporter {
  const trackerRef = useRef<EpisodeProgressTracker | null>(null);

  const markUserActivity = useCallback((currentTimeSeconds: number) => {
    const tracker = trackerRef.current;
    if (!tracker || !Number.isFinite(currentTimeSeconds)) return;
    tracker.latestSeconds = Math.max(0, Math.floor(currentTimeSeconds));
    tracker.hasActivity = true;
  }, []);

  const reportTick = useCallback((currentTimeSeconds: number) => {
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
  }, []);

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
    [durationSeconds],
  );

  // 为当前分集访问建立独立追踪器，挂载进会话+番剧共享串行队列
  useEffect(() => {
    if (!enabled || !animeId || !episodeId || !accountId) {
      trackerRef.current = null;
      return;
    }

    globalVisitSeq += 1;
    const sessionEpoch = webAuthStore.getState().sessionEpoch;
    const tracker: EpisodeProgressTracker = {
      scopeKey: `${sessionEpoch}:${accountId}:${animeId}`,
      visitKey: `${sessionEpoch}:${globalVisitSeq}`,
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
  }, [accountId, animeId, enabled, episodeId]);

  return {
    reportTick,
    flush,
    markUserActivity,
  };
}
