import { useQuery } from "@tanstack/react-query";
import { API_CODES, ApiError, getErrorMessage } from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import { Skeleton } from "@yozora/ui/components/skeleton";
import { StateView } from "@yozora/ui/components/state-view";
import { cn } from "@yozora/ui/lib/utils";
import {
  AlertCircle,
  ArrowLeft,
  Bookmark,
  BookmarkCheck,
  ChevronLeft,
  ChevronRight,
  Film,
  ListVideo,
  MessageSquare,
} from "lucide-react";
import { motion } from "motion/react";
import {
  lazy,
  Suspense,
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
} from "react";
import {
  Link,
  Navigate,
  useLocation,
  useNavigate,
  useParams,
} from "react-router";
import { toast } from "sonner";
import {
  PageReveal,
  TabPanelTransition,
  YOZORA_SPRING,
  YOZORA_TAB_SPRING,
} from "@/components/MotionPrimitives";
import {
  buildProgressMap,
  findAdjacentPlayableEpisodes,
  formatEpisodeLabel,
  shouldAutoResume,
} from "@/features/anime/lib/episode-helpers";
import { useAnimeFavoriteMutation } from "@/features/anime/lib/useAnimeFavoriteMutation";
import {
  useWebAuth,
  webAnimeApi,
  webDanmakuApi,
  webEpisodeApi,
  webEpisodeVideoApi,
  webFavoriteApi,
  webWatchApi,
} from "@/lib/client";
import { WatchDanmakuPanel } from "./components/WatchDanmakuPanel";
import { WatchEpisodeInfoCard } from "./components/WatchEpisodeInfoCard";
import { WatchEpisodePanel } from "./components/WatchEpisodePanel";
import type { YozoraVideoPlayerHandle } from "./components/YozoraVideoPlayer";
import {
  readAutoNextPreference,
  writeAutoNextPreference,
} from "./lib/danmaku-mapper";
import { useEpisodeDanmakuCache } from "./lib/useEpisodeDanmakuCache";
import { useWatchProgressReporter } from "./lib/useWatchProgressReporter";

const AUTO_NEXT_DELAY_MS = 1200;

const LazyVideoPlayer = lazy(() =>
  import("./components/YozoraVideoPlayer").then((mod) => ({
    default: mod.YozoraVideoPlayer,
  })),
);

/** 沉浸式分集播放页：多清晰度 HLS、时间轴弹幕、断点续播与选集侧栏 */
export function WatchPage() {
  const { animeId, episodeId } = useParams<{
    animeId: string;
    episodeId: string;
  }>();
  const navigate = useNavigate();
  const location = useLocation();
  const shouldAutoPlay =
    (location.state as { autoPlay?: boolean } | null)?.autoPlay === true;

  const authStatus = useWebAuth((state) => state.status);
  const accountId = useWebAuth((state) => state.account?.id ?? null);
  const isAuthenticated = authStatus === "authenticated";

  const playerRef = useRef<YozoraVideoPlayerHandle | null>(null);
  const autoNextTimerRef = useRef<number | null>(null);
  const [autoNext, setAutoNext] = useState<boolean>(readAutoNextPreference);
  const [sideTab, setSideTab] = useState<"episodes" | "danmaku">("episodes");

  const cancelAutoNextTimer = useCallback(() => {
    if (autoNextTimerRef.current !== null) {
      window.clearTimeout(autoNextTimerRef.current);
      autoNextTimerRef.current = null;
    }
  }, []);

  const handleAutoNextChange = useCallback(
    (enabled: boolean) => {
      setAutoNext(enabled);
      writeAutoNextPreference(enabled);
      if (!enabled) {
        cancelAutoNextTimer();
      }
    },
    [cancelAutoNextTimer],
  );

  // 切集或卸载时取消尚未触发的自动连播定时跳转
  useEffect(() => {
    if (episodeId) {
      cancelAutoNextTimer();
    }
    return cancelAutoNextTimer;
  }, [cancelAutoNextTimer, episodeId]);

  const animeQuery = useQuery({
    queryKey: ["web", "anime", "detail", animeId],
    queryFn: () => webAnimeApi.getAnimeDetail(animeId as string),
    enabled: Boolean(animeId),
  });

  const episodesQuery = useQuery({
    queryKey: ["web", "anime", "episodes", animeId],
    queryFn: () => webEpisodeApi.listEpisodes(animeId as string),
    enabled: Boolean(animeId),
  });

  const episodeDetailQuery = useQuery({
    queryKey: ["web", "episode", "detail", episodeId],
    queryFn: () => webEpisodeApi.getEpisodeDetail(episodeId as string),
    enabled: Boolean(episodeId),
  });

  const playSourceQuery = useQuery({
    queryKey: ["web", "episode", "play-source", episodeId],
    queryFn: () => webEpisodeVideoApi.getPlaySource(episodeId as string),
    enabled: Boolean(episodeId),
  });

  const overviewQuery = useQuery({
    queryKey: ["web", "interaction", "overview", animeId, accountId ?? "guest"],
    queryFn: () =>
      webFavoriteApi.getAnimeInteractionOverview(animeId as string),
    enabled: Boolean(animeId) && authStatus !== "hydrating",
  });

  const danmakusQuery = useQuery({
    queryKey: ["web", "danmakus", episodeId, accountId ?? "guest"],
    queryFn: () => webDanmakuApi.listEpisodeDanmakus(episodeId as string),
    enabled: Boolean(episodeId) && authStatus !== "hydrating",
  });

  const episodeProgressQuery = useQuery({
    queryKey: ["web", "watch", "episode-progress", episodeId, accountId],
    queryFn: () => webWatchApi.getEpisodeProgress(episodeId as string),
    enabled: Boolean(episodeId) && isAuthenticated,
  });

  const animeProgressesQuery = useQuery({
    queryKey: ["web", "watch", "progresses", animeId, accountId],
    queryFn: () => webWatchApi.listAnimeProgresses(animeId as string),
    enabled: Boolean(animeId) && isAuthenticated,
  });

  const { toggleFavorite, isPending: isFavoritePending } =
    useAnimeFavoriteMutation(animeId);
  const {
    onDanmakuSent,
    onDanmakuSessionMismatch,
    deleteDanmaku,
    deletingDanmakuId,
  } = useEpisodeDanmakuCache(animeId, accountId);

  const episodes = episodesQuery.data ?? [];
  const danmakus = danmakusQuery.data ?? [];
  const progressMap = useMemo(
    () => buildProgressMap(animeProgressesQuery.data),
    [animeProgressesQuery.data],
  );
  const adjacent = useMemo(
    () =>
      episodeId
        ? findAdjacentPlayableEpisodes(episodes, episodeId)
        : { prev: null, next: null },
    [episodeId, episodes],
  );

  const initialResumeSeconds = useMemo(() => {
    const progress = episodeProgressQuery.data;
    return shouldAutoResume(progress)
      ? (progress?.progressSeconds ?? null)
      : null;
  }, [episodeProgressQuery.data]);
  const isResumeResolved =
    authStatus !== "hydrating" &&
    (!isAuthenticated || !episodeProgressQuery.isPending);

  const reporter = useWatchProgressReporter({
    animeId: playSourceQuery.data?.animeId ?? animeId,
    episodeId,
    accountId,
    enabled: isAuthenticated && Boolean(playSourceQuery.data),
    durationSeconds:
      playSourceQuery.data?.durationSeconds ??
      episodeDetailQuery.data?.durationSeconds ??
      0,
  });

  const handlePause = useCallback(
    (currentTime: number) => reporter.flush(currentTime),
    [reporter],
  );

  const handleSeeked = useCallback(
    (currentTime: number) => reporter.flush(currentTime, { force: true }),
    [reporter],
  );

  const handleEnded = useCallback(
    (currentTime: number) => {
      reporter.flush(currentTime, { force: true, markCompleted: true });

      if (autoNext && animeId && adjacent.next) {
        const nextEp = adjacent.next;
        toast.info(`即将自动连播 ${formatEpisodeLabel(nextEp)}`);
        cancelAutoNextTimer();
        autoNextTimerRef.current = window.setTimeout(() => {
          autoNextTimerRef.current = null;
          navigate(`/animes/${animeId}/watch/${nextEp.id}`, {
            state: { autoPlay: true },
          });
        }, AUTO_NEXT_DELAY_MS);
      }
    },
    [adjacent.next, animeId, autoNext, cancelAutoNextTimer, navigate, reporter],
  );

  if (!animeId || !episodeId) {
    return (
      <StateView
        icon={<Film className="size-5" />}
        title="播放地址无效"
        description="请从番剧详情页选择分集进入播放"
        action={
          <Button asChild variant="outline">
            <Link to="/animes">返回番剧目录</Link>
          </Button>
        }
      />
    );
  }

  // 若 URL 中的 animeId 与分集实际归属不一致，自动规范重定向
  const canonicalAnimeId =
    episodeDetailQuery.data?.animeId ?? playSourceQuery.data?.animeId;
  if (canonicalAnimeId && canonicalAnimeId !== animeId) {
    return (
      <Navigate to={`/animes/${canonicalAnimeId}/watch/${episodeId}`} replace />
    );
  }

  const episodeNotFound =
    episodeDetailQuery.isError &&
    episodeDetailQuery.error instanceof ApiError &&
    (episodeDetailQuery.error.httpStatus === 404 ||
      episodeDetailQuery.error.code === API_CODES.EPISODE_NOT_FOUND);

  if (episodeNotFound) {
    return (
      <StateView
        icon={<Film className="size-5" />}
        title="未找到该分集"
        description="该分集可能尚未上架或已被移除"
        action={
          <Button asChild variant="outline">
            <Link to={`/animes/${animeId}`}>返回番剧详情</Link>
          </Button>
        }
      />
    );
  }

  const anime = animeQuery.data;
  const episode = episodeDetailQuery.data;
  const playSource = playSourceQuery.data;
  const favorited = overviewQuery.data?.favorited === true;
  const currentLabel = episode ? formatEpisodeLabel(episode) : "分集播放";

  const isPlaySourceUnavailable =
    playSourceQuery.isError &&
    playSourceQuery.error instanceof ApiError &&
    (playSourceQuery.error.code === API_CODES.EPISODE_VIDEO_NOT_READY ||
      playSourceQuery.error.httpStatus === 404);

  const playerSkeleton = (
    <div className="overflow-hidden rounded-3xl border border-border/60 bg-card">
      <Skeleton className="aspect-video w-full rounded-none" />
      <div className="flex items-center justify-between px-4 py-3">
        <Skeleton className="h-8 w-64 rounded-full" />
        <Skeleton className="h-8 w-24 rounded-full" />
      </div>
    </div>
  );

  return (
    <PageReveal className="space-y-6">
      {/* 顶部极简导航与快捷操作栏（不与下方分集标题重复） */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <Link
          to={`/animes/${animeId}`}
          className="inline-flex min-w-0 items-center gap-2 text-sm font-medium text-muted-foreground transition-colors hover:text-foreground"
        >
          <ArrowLeft className="size-4 shrink-0" />
          <span className="truncate">{anime?.title ?? "返回番剧详情"}</span>
        </Link>

        <div className="flex shrink-0 items-center gap-2">
          <Button
            type="button"
            size="sm"
            variant="outline"
            disabled={!adjacent.prev}
            onClick={() => {
              if (adjacent.prev) {
                navigate(`/animes/${animeId}/watch/${adjacent.prev.id}`);
              }
            }}
            className="h-8 rounded-full px-3 text-xs"
          >
            <ChevronLeft className="size-3.5" />
            上一集
          </Button>
          <Button
            type="button"
            size="sm"
            variant="outline"
            disabled={!adjacent.next}
            onClick={() => {
              if (adjacent.next) {
                navigate(`/animes/${animeId}/watch/${adjacent.next.id}`);
              }
            }}
            className="h-8 rounded-full px-3 text-xs"
          >
            下一集
            <ChevronRight className="size-3.5" />
          </Button>
          <motion.div whileTap={{ scale: 0.95 }} transition={YOZORA_SPRING}>
            <Button
              type="button"
              size="sm"
              variant={favorited ? "secondary" : "outline"}
              disabled={isFavoritePending || authStatus === "hydrating"}
              onClick={() => toggleFavorite(overviewQuery.data?.favorited)}
              className={cn(
                "h-8 rounded-full px-3.5 text-xs",
                favorited &&
                  "border border-primary/35 bg-primary/14 text-primary hover:bg-primary/20",
              )}
            >
              {favorited ? (
                <>
                  <BookmarkCheck className="size-3.5" />
                  已收藏
                </>
              ) : (
                <>
                  <Bookmark className="size-3.5" />
                  收藏
                </>
              )}
            </Button>
          </motion.div>
        </div>
      </div>

      {/* 主体：左影院播放器 + 下方精简信息；右液态玻璃选集/弹幕侧栏 */}
      <div className="grid grid-cols-1 gap-6 xl:grid-cols-[minmax(0,1fr)_350px] xl:items-start">
        <div className="min-w-0 space-y-5">
          {playSourceQuery.isPending ? (
            playerSkeleton
          ) : playSourceQuery.isError || !playSource ? (
            <StateView
              icon={
                isPlaySourceUnavailable ? (
                  <Film className="size-5" />
                ) : (
                  <AlertCircle className="size-5" />
                )
              }
              title={
                isPlaySourceUnavailable
                  ? "该分集暂未就绪可播视频"
                  : "播放源加载失败"
              }
              description={
                isPlaySourceUnavailable
                  ? "视频源暂未就绪，可以切换其他已上线分集"
                  : getErrorMessage(playSourceQuery.error)
              }
              className="rounded-3xl"
              action={
                <div className="flex flex-wrap gap-2">
                  {!isPlaySourceUnavailable && (
                    <Button
                      type="button"
                      variant="outline"
                      onClick={() => void playSourceQuery.refetch()}
                    >
                      重试
                    </Button>
                  )}
                  {adjacent.next && (
                    <Button asChild>
                      <Link to={`/animes/${animeId}/watch/${adjacent.next.id}`}>
                        播放下一集 ({formatEpisodeLabel(adjacent.next)})
                      </Link>
                    </Button>
                  )}
                  <Button asChild variant="outline">
                    <Link to={`/animes/${animeId}`}>返回番剧详情</Link>
                  </Button>
                </div>
              }
            />
          ) : (
            <Suspense fallback={playerSkeleton}>
              <LazyVideoPlayer
                ref={playerRef}
                playSource={playSource}
                posterUrl={anime?.bannerUrl ?? anime?.coverUrl ?? null}
                danmakus={danmakus}
                isAuthenticated={isAuthenticated}
                initialResumeSeconds={initialResumeSeconds}
                isResumeResolved={isResumeResolved}
                autoPlay={shouldAutoPlay}
                onPlayStart={cancelAutoNextTimer}
                onTimeTick={reporter.reportTick}
                onActivity={reporter.markUserActivity}
                onPause={handlePause}
                onSeeked={handleSeeked}
                onEnded={handleEnded}
                onDanmakuSent={onDanmakuSent}
                onDanmakuSessionMismatch={onDanmakuSessionMismatch}
              />
            </Suspense>
          )}

          <WatchEpisodeInfoCard
            currentLabel={currentLabel}
            episode={episode}
            playSource={playSource}
          />
        </div>

        {/* 右侧选集 / 弹幕液态玻璃侧栏（丝滑胶囊切换 + AnimatePresence 过渡） */}
        <aside className="yozora-liquid-glass rounded-3xl p-4 sm:p-5">
          <div className="mb-4 grid grid-cols-2 rounded-full bg-foreground/[0.05] p-1 dark:bg-white/[0.06]">
            {(
              [
                { key: "episodes", label: "选集", icon: ListVideo },
                {
                  key: "danmaku",
                  label: `弹幕 ${danmakus.length}`,
                  icon: MessageSquare,
                },
              ] as const
            ).map(({ key, label, icon: Icon }) => {
              const active = sideTab === key;
              return (
                <button
                  key={key}
                  type="button"
                  onClick={() => setSideTab(key)}
                  className={cn(
                    "relative inline-flex items-center justify-center gap-1.5 rounded-full py-1.5 text-xs font-medium transition-colors",
                    active
                      ? "text-primary-foreground"
                      : "text-muted-foreground hover:text-foreground",
                  )}
                >
                  {active && (
                    <motion.span
                      layoutId="watch-side-tab"
                      transition={YOZORA_TAB_SPRING}
                      className="absolute inset-0 rounded-full bg-primary"
                    />
                  )}
                  <Icon className="relative z-10 size-3.5" />
                  <span className="relative z-10">{label}</span>
                </button>
              );
            })}
          </div>

          <TabPanelTransition transitionKey={sideTab}>
            {sideTab === "episodes" ? (
              episodesQuery.isPending ? (
                <div className="space-y-2">
                  <Skeleton className="h-12 w-full rounded-xl" />
                  <Skeleton className="h-12 w-full rounded-xl" />
                  <Skeleton className="h-12 w-full rounded-xl" />
                </div>
              ) : episodesQuery.isError ? (
                <div className="flex flex-col items-center justify-center gap-2.5 py-10 text-center text-xs text-muted-foreground">
                  <p>选集列表加载失败</p>
                  <Button
                    type="button"
                    size="sm"
                    variant="outline"
                    onClick={() => void episodesQuery.refetch()}
                  >
                    重试
                  </Button>
                </div>
              ) : (
                <WatchEpisodePanel
                  animeId={animeId}
                  currentEpisodeId={episodeId}
                  episodes={episodes}
                  progressMap={progressMap}
                  autoNext={autoNext}
                  onAutoNextChange={handleAutoNextChange}
                />
              )
            ) : (
              <WatchDanmakuPanel
                danmakus={danmakus}
                isLoading={danmakusQuery.isPending}
                isError={danmakusQuery.isError}
                onRetry={() => void danmakusQuery.refetch()}
                isAuthenticated={isAuthenticated}
                deletingId={deletingDanmakuId}
                onSeekTo={(seconds) => playerRef.current?.seekTo(seconds)}
                onDeleteDanmaku={(danmakuId) =>
                  deleteDanmaku(danmakuId, episodeId, animeId)
                }
              />
            )}
          </TabPanelTransition>
        </aside>
      </div>
    </PageReveal>
  );
}
