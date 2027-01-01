import { keepPreviousData, useQuery } from "@tanstack/react-query";
import {
  ANIME_RANKING_TYPE_LABELS,
  ANIME_RANKING_TYPES,
  type AnimeRankingItem,
  type AnimeRankingType,
  formatDateTime,
  getErrorMessage,
} from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import { Skeleton } from "@yozora/ui/components/skeleton";
import { StateView } from "@yozora/ui/components/state-view";
import { cn } from "@yozora/ui/lib/utils";
import { Trophy, Tv } from "lucide-react";
import { motion } from "motion/react";
import { Link, useSearchParams } from "react-router";
import { formatEpisodeBadge } from "@/components/AnimeCard";
import {
  PageReveal,
  StaggerGrid,
  StaggerItem,
  TabPanelTransition,
  YOZORA_SPRING,
  YOZORA_TAB_SPRING,
} from "@/components/MotionPrimitives";
import { webCategoryApi, webRankingApi } from "@/lib/client";

const POSITIVE_ID_PATTERN = /^[1-9]\d*$/;

function parseRankingType(raw: string | null): AnimeRankingType {
  return raw && ANIME_RANKING_TYPES.includes(raw as AnimeRankingType)
    ? (raw as AnimeRankingType)
    : "HOT";
}

function getMetricLabel(
  item: AnimeRankingItem,
  type: AnimeRankingType,
): string {
  if (type === "SCORE") {
    return item.averageScore !== null
      ? `${item.averageScore.toFixed(1)} 分`
      : "-";
  }
  if (type === "FAVORITE") return `${item.favoriteCount.toLocaleString()} 收藏`;
  if (type === "DANMAKU") return `${item.danmakuCount.toLocaleString()} 弹幕`;
  return `热度 ${Math.round(item.hotScore).toLocaleString()}`;
}

function PodiumCard({
  item,
  type,
}: {
  item: AnimeRankingItem;
  type: AnimeRankingType;
}) {
  const subMeta = [
    item.category?.name ?? null,
    item.releaseYear ? `${item.releaseYear} 年` : null,
  ]
    .filter(Boolean)
    .join(" · ");

  return (
    <motion.div
      whileHover={{ y: -4 }}
      whileTap={{ scale: 0.985 }}
      transition={YOZORA_SPRING}
    >
      <Link
        to={`/animes/${item.id}`}
        className="yozora-liquid-glass yozora-liquid-glass-interactive group relative flex h-full overflow-hidden rounded-2xl p-4"
      >
        {item.coverUrl && (
          <img
            src={item.coverUrl}
            alt=""
            aria-hidden="true"
            className="pointer-events-none absolute inset-0 size-full scale-125 object-cover opacity-14 blur-2xl transition-opacity duration-300 group-hover:opacity-24"
          />
        )}

        <div className="relative flex w-full gap-4">
          <div className="relative aspect-[3/4] w-24 shrink-0 overflow-hidden rounded-xl bg-muted/50 ring-1 ring-white/15 sm:w-26">
            {item.coverUrl ? (
              <img
                src={item.coverUrl}
                alt={item.title}
                className="size-full object-cover transition-transform duration-500 group-hover:scale-105"
              />
            ) : (
              <div className="flex size-full items-center justify-center text-muted-foreground/50">
                <Tv className="size-6" />
              </div>
            )}
            <span
              className={cn(
                "absolute top-2 left-2 flex h-6 min-w-6 items-center justify-center rounded-md px-1.5 font-mono text-xs font-bold",
                item.rank === 1
                  ? "bg-amber-400 text-slate-950"
                  : item.rank === 2
                    ? "bg-slate-200 text-slate-900"
                    : "bg-orange-400 text-slate-950",
              )}
            >
              {item.rank}
            </span>
          </div>

          <div className="flex min-w-0 flex-1 flex-col justify-between py-0.5">
            <div className="space-y-1.5">
              <h2 className="line-clamp-2 text-base font-semibold leading-snug text-foreground transition-colors group-hover:text-primary">
                {item.title}
              </h2>
              {subMeta && (
                <p className="truncate text-xs text-muted-foreground">
                  {subMeta}
                </p>
              )}
            </div>

            <div className="flex items-baseline justify-between gap-2 pt-3">
              <span className="font-mono text-sm font-semibold text-primary">
                {getMetricLabel(item, type)}
              </span>
              {item.averageScore !== null && type !== "SCORE" && (
                <span className="font-mono text-xs font-semibold text-amber-500 dark:text-amber-300">
                  {item.averageScore.toFixed(1)} 分
                </span>
              )}
            </div>
          </div>
        </div>
      </Link>
    </motion.div>
  );
}

/** 用户端多维度番剧排行榜页 */
export function RankingsPage() {
  const [searchParams, setSearchParams] = useSearchParams();
  const type = parseRankingType(searchParams.get("type"));
  const rawCategoryId = searchParams.get("categoryId")?.trim();
  const categoryId =
    rawCategoryId && POSITIVE_ID_PATTERN.test(rawCategoryId)
      ? rawCategoryId
      : undefined;

  const categoriesQuery = useQuery({
    queryKey: ["web", "categories"],
    queryFn: () => webCategoryApi.listCategories(),
    staleTime: 5 * 60_000,
  });

  const rankingQuery = useQuery({
    queryKey: ["web", "rankings", "page", { type, categoryId }],
    queryFn: () =>
      webRankingApi.getAnimeRanking({ type, categoryId, limit: 50 }),
    staleTime: 60_000,
    placeholderData: keepPreviousData,
  });

  const updateParams = (patch: {
    type?: AnimeRankingType;
    categoryId?: string | null;
  }) => {
    const next = new URLSearchParams(searchParams);
    if (patch.type !== undefined) {
      if (patch.type === "HOT") next.delete("type");
      else next.set("type", patch.type);
    }
    if (patch.categoryId !== undefined) {
      if (patch.categoryId) next.set("categoryId", patch.categoryId);
      else next.delete("categoryId");
    }
    setSearchParams(next);
  };

  const isSwitching = rankingQuery.isPlaceholderData;
  const displayedType = rankingQuery.data?.type ?? type;
  const displayedCategoryId = rankingQuery.data?.categoryId ?? null;
  const items = rankingQuery.isError ? [] : (rankingQuery.data?.items ?? []);
  const topThree = items.slice(0, 3);
  const restItems = items.slice(3);

  return (
    <PageReveal className="space-y-8">
      <div className="space-y-4">
        <div className="flex flex-wrap items-baseline justify-between gap-3">
          <h1 className="font-display text-2xl font-semibold">排行榜</h1>
          {isSwitching ? (
            <span className="text-xs text-muted-foreground">
              正在切换榜单...
            </span>
          ) : (
            rankingQuery.data?.updatedAt &&
            !rankingQuery.isError && (
              <span className="font-mono text-xs text-muted-foreground">
                更新于 {formatDateTime(rankingQuery.data.updatedAt)}
              </span>
            )
          )}
        </div>

        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="yozora-surface inline-flex flex-wrap items-center rounded-full p-1">
            {ANIME_RANKING_TYPES.map((item) => {
              const active = type === item;
              return (
                <button
                  key={item}
                  type="button"
                  onClick={() => updateParams({ type: item })}
                  className={cn(
                    "relative rounded-full px-4 py-1.5 text-[13px] font-medium transition-colors",
                    active
                      ? "text-primary-foreground"
                      : "text-muted-foreground hover:text-foreground",
                  )}
                >
                  {active && (
                    <motion.span
                      layoutId="web-ranking-type"
                      transition={YOZORA_TAB_SPRING}
                      className="absolute inset-0 rounded-full bg-primary"
                    />
                  )}
                  <span className="relative z-10">
                    {ANIME_RANKING_TYPE_LABELS[item]}
                  </span>
                </button>
              );
            })}
          </div>

          {(categoriesQuery.data?.length ?? 0) > 0 && (
            <div className="flex flex-wrap items-center gap-1.5">
              <button
                type="button"
                onClick={() => updateParams({ categoryId: null })}
                className={cn(
                  "rounded-full px-3.5 py-1.5 text-[13px] font-medium transition-colors",
                  !categoryId
                    ? "bg-foreground/12 text-foreground"
                    : "text-muted-foreground hover:bg-foreground/6 hover:text-foreground",
                )}
              >
                全部分类
              </button>
              {(categoriesQuery.data ?? []).map((cat) => (
                <button
                  key={cat.id}
                  type="button"
                  onClick={() => updateParams({ categoryId: cat.id })}
                  className={cn(
                    "rounded-full px-3.5 py-1.5 text-[13px] font-medium transition-colors",
                    categoryId === cat.id
                      ? "bg-foreground/12 text-foreground"
                      : "text-muted-foreground hover:bg-foreground/6 hover:text-foreground",
                  )}
                >
                  {cat.name}
                </button>
              ))}
            </div>
          )}
        </div>
      </div>

      {rankingQuery.isLoading || (isSwitching && items.length === 0) ? (
        <div className="space-y-4">
          <div className="grid gap-4 lg:grid-cols-3">
            <Skeleton className="h-44 rounded-2xl" />
            <Skeleton className="h-44 rounded-2xl" />
            <Skeleton className="h-44 rounded-2xl" />
          </div>
          <Skeleton className="h-16 rounded-xl" />
          <Skeleton className="h-16 rounded-xl" />
          <Skeleton className="h-16 rounded-xl" />
        </div>
      ) : rankingQuery.isError ? (
        <StateView
          icon={<Trophy className="size-5" />}
          title="排行榜加载失败"
          description={getErrorMessage(rankingQuery.error)}
          action={
            <Button
              type="button"
              variant="outline"
              className="rounded-full"
              onClick={() => void rankingQuery.refetch()}
            >
              重试
            </Button>
          }
        />
      ) : items.length === 0 ? (
        <StateView
          icon={<Trophy className="size-5" />}
          title="暂无上榜番剧"
          description={
            type === "SCORE"
              ? "高分榜仅收录达到最低评分人数门槛的番剧"
              : undefined
          }
        />
      ) : (
        <div inert={isSwitching} aria-busy={isSwitching}>
          <TabPanelTransition
            transitionKey={`${displayedType}-${displayedCategoryId ?? "all"}`}
            className={cn(
              "space-y-6 transition-opacity",
              isSwitching
                ? "pointer-events-none opacity-50"
                : rankingQuery.isFetching && "opacity-65",
            )}
          >
            <StaggerGrid className="grid gap-4 lg:grid-cols-3">
              {topThree.map((item) => (
                <StaggerItem key={item.id}>
                  <PodiumCard item={item} type={displayedType} />
                </StaggerItem>
              ))}
            </StaggerGrid>

            {restItems.length > 0 && (
              <div className="yozora-liquid-glass divide-y divide-border/45 overflow-hidden rounded-2xl">
                {restItems.map((item) => (
                  <Link
                    key={item.id}
                    to={`/animes/${item.id}`}
                    className="group flex items-center gap-4 px-4 py-3 transition-colors hover:bg-foreground/5"
                  >
                    <span className="w-7 shrink-0 text-center font-mono text-sm font-semibold text-muted-foreground">
                      {item.rank}
                    </span>

                    {item.coverUrl ? (
                      <img
                        src={item.coverUrl}
                        alt={item.title}
                        loading="lazy"
                        className="h-14 w-10.5 shrink-0 rounded-lg object-cover ring-1 ring-border/50"
                      />
                    ) : (
                      <div className="flex h-14 w-10.5 shrink-0 items-center justify-center rounded-lg bg-muted/60 text-muted-foreground">
                        <Tv className="size-4" />
                      </div>
                    )}

                    <div className="min-w-0 flex-1">
                      <p className="truncate text-[15px] font-medium text-foreground transition-colors group-hover:text-primary">
                        {item.title}
                      </p>
                      <p className="mt-0.5 truncate text-[13px] text-muted-foreground">
                        {[
                          item.category?.name ?? null,
                          item.releaseYear ? `${item.releaseYear} 年` : null,
                          formatEpisodeBadge(item),
                        ]
                          .filter(Boolean)
                          .join(" · ")}
                      </p>
                    </div>

                    <div className="flex shrink-0 items-center gap-4 text-right font-mono text-[13px]">
                      {item.averageScore !== null &&
                        displayedType !== "SCORE" && (
                          <span className="hidden text-amber-500 sm:inline dark:text-amber-300">
                            {item.averageScore.toFixed(1)} 分
                          </span>
                        )}
                      <span className="font-semibold text-foreground">
                        {getMetricLabel(item, displayedType)}
                      </span>
                    </div>
                  </Link>
                ))}
              </div>
            )}
          </TabPanelTransition>
        </div>
      )}
    </PageReveal>
  );
}
