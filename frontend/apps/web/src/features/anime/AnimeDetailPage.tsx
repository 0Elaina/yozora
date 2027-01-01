import { useQuery } from "@tanstack/react-query";
import { API_CODES, ApiError, getErrorMessage } from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import { Skeleton } from "@yozora/ui/components/skeleton";
import { StateView } from "@yozora/ui/components/state-view";
import { AlertCircle, ArrowLeft, Tv } from "lucide-react";
import { useMemo } from "react";
import { Link, useParams } from "react-router";
import { PageReveal } from "@/components/MotionPrimitives";
import {
  useWebAuth,
  webAnimeApi,
  webEpisodeApi,
  webFavoriteApi,
  webWatchApi,
} from "@/lib/client";
import { AnimeHeroSection } from "./components/AnimeHeroSection";
import { EpisodeSelectorGrid } from "./components/EpisodeSelectorGrid";
import { buildProgressMap, resolvePrimaryEpisode } from "./lib/episode-helpers";
import { useAnimeFavoriteMutation } from "./lib/useAnimeFavoriteMutation";

const EPISODE_SKELETON_KEYS = [
  "ep-1",
  "ep-2",
  "ep-3",
  "ep-4",
  "ep-5",
  "ep-6",
  "ep-7",
  "ep-8",
] as const;

/** 番剧详情页：基础资料、互动概览、收藏与分集进度选集 */
export function AnimeDetailPage() {
  const { animeId } = useParams<{ animeId: string }>();
  const authStatus = useWebAuth((state) => state.status);
  const accountId = useWebAuth((state) => state.account?.id ?? null);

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

  const overviewQuery = useQuery({
    queryKey: ["web", "interaction", "overview", animeId, accountId ?? "guest"],
    queryFn: () =>
      webFavoriteApi.getAnimeInteractionOverview(animeId as string),
    enabled: Boolean(animeId) && authStatus !== "hydrating",
  });

  const progressesQuery = useQuery({
    queryKey: ["web", "watch", "progresses", animeId, accountId],
    queryFn: () => webWatchApi.listAnimeProgresses(animeId as string),
    enabled: Boolean(animeId) && authStatus === "authenticated",
  });

  const { toggleFavorite, isPending: isFavoritePending } =
    useAnimeFavoriteMutation(animeId);

  const episodes = episodesQuery.data ?? [];
  const progressMap = useMemo(
    () => buildProgressMap(progressesQuery.data),
    [progressesQuery.data],
  );
  const primaryAction = useMemo(
    () => resolvePrimaryEpisode(episodes, overviewQuery.data?.lastWatched),
    [episodes, overviewQuery.data?.lastWatched],
  );

  if (!animeId) {
    return (
      <StateView
        icon={<Tv className="size-5" />}
        title="番剧地址无效"
        description="请从番剧目录重新进入"
        action={
          <Button asChild variant="outline">
            <Link to="/animes">返回番剧目录</Link>
          </Button>
        }
      />
    );
  }

  if (animeQuery.isPending) {
    return <AnimeDetailSkeleton />;
  }

  if (animeQuery.isError) {
    const isNotFound =
      animeQuery.error instanceof ApiError &&
      (animeQuery.error.httpStatus === 404 ||
        animeQuery.error.code === API_CODES.ANIME_NOT_FOUND);

    if (isNotFound) {
      return (
        <StateView
          icon={<Tv className="size-5" />}
          title="未找到该番剧"
          description="该番剧可能已下架或不存在"
          action={
            <Button asChild variant="outline">
              <Link to="/animes">返回番剧目录</Link>
            </Button>
          }
        />
      );
    }

    return (
      <StateView
        icon={<AlertCircle className="size-5" />}
        title="番剧详情加载失败"
        description={getErrorMessage(animeQuery.error)}
        action={
          <Button
            type="button"
            variant="outline"
            onClick={() => void animeQuery.refetch()}
          >
            重试
          </Button>
        }
      />
    );
  }

  const anime = animeQuery.data;

  return (
    <PageReveal className="space-y-8">
      <div className="flex items-center">
        <Link
          to="/animes"
          className="inline-flex items-center gap-1.5 text-sm text-muted-foreground transition-colors hover:text-foreground"
        >
          <ArrowLeft className="size-4" />
          返回目录
        </Link>
      </div>

      <AnimeHeroSection
        anime={anime}
        overview={overviewQuery.data}
        primaryAction={primaryAction}
        isFavoritePending={isFavoritePending}
        isAuthHydrating={authStatus === "hydrating"}
        onToggleFavorite={() => toggleFavorite(overviewQuery.data?.favorited)}
      />

      {episodesQuery.isPending ? (
        <div className="yozora-liquid-glass rounded-3xl p-6">
          <Skeleton className="mb-4 h-6 w-24" />
          <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5">
            {EPISODE_SKELETON_KEYS.map((key) => (
              <Skeleton key={key} className="h-18 rounded-2xl" />
            ))}
          </div>
        </div>
      ) : episodesQuery.isError ? (
        <StateView
          icon={<AlertCircle className="size-5" />}
          title="分集列表加载失败"
          description={getErrorMessage(episodesQuery.error)}
          action={
            <Button
              type="button"
              variant="outline"
              onClick={() => void episodesQuery.refetch()}
            >
              重试
            </Button>
          }
        />
      ) : (
        <EpisodeSelectorGrid
          animeId={anime.id}
          episodes={episodes}
          progressMap={progressMap}
          lastWatchedEpisodeId={overviewQuery.data?.lastWatched?.episodeId}
        />
      )}
    </PageReveal>
  );
}

function AnimeDetailSkeleton() {
  return (
    <div className="space-y-6">
      <Skeleton className="h-5 w-24" />
      <div className="rounded-3xl border border-border/60 p-6 sm:p-8">
        <div className="grid gap-6 lg:grid-cols-[220px_minmax(0,1fr)]">
          <Skeleton className="mx-auto aspect-[3/4] w-44 rounded-2xl sm:w-52 lg:mx-0 lg:w-full" />
          <div className="space-y-4">
            <div className="flex gap-2">
              <Skeleton className="h-5 w-16 rounded-full" />
              <Skeleton className="h-5 w-20 rounded-full" />
            </div>
            <Skeleton className="h-9 w-2/3" />
            <Skeleton className="h-4 w-1/3" />
            <div className="flex gap-2">
              <Skeleton className="h-6 w-14 rounded-lg" />
              <Skeleton className="h-6 w-14 rounded-lg" />
              <Skeleton className="h-6 w-14 rounded-lg" />
            </div>
            <Skeleton className="h-16 w-full" />
            <div className="flex gap-3 pt-2">
              <Skeleton className="h-11 w-44 rounded-full" />
              <Skeleton className="h-11 w-28 rounded-full" />
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
