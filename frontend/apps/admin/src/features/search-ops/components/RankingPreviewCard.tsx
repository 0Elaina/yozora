import { keepPreviousData, useMutation, useQuery } from "@tanstack/react-query";
import {
  ANIME_RANKING_TYPE_LABELS,
  ANIME_RANKING_TYPES,
  type AnimeRankingItem,
  type AnimeRankingType,
  formatDateTime,
  getErrorMessage,
} from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@yozora/ui/components/select";
import { Skeleton } from "@yozora/ui/components/skeleton";
import { cn } from "@yozora/ui/lib/utils";
import { RefreshCw, Star, Trophy, Tv } from "lucide-react";
import { motion } from "motion/react";
import { useState } from "react";
import { Link } from "react-router";
import { toast } from "sonner";
import {
  adminQueryClient,
  adminRankingApi,
  publicCategoryApi,
  publicRankingApi,
} from "@/lib/client";

const ALL_CATEGORY = "__ALL__";

function getRankBadgeClass(rank: number): string {
  if (rank === 1)
    return "border-amber-500/40 bg-amber-500/15 text-amber-700 dark:text-amber-300";
  if (rank === 2)
    return "border-slate-400/40 bg-slate-400/15 text-slate-700 dark:text-slate-300";
  if (rank === 3)
    return "border-orange-500/40 bg-orange-500/15 text-orange-700 dark:text-orange-300";
  return "border-border/70 bg-muted/50 text-muted-foreground";
}

function formatRankingMetric(
  item: AnimeRankingItem,
  type: AnimeRankingType,
): string {
  if (type === "SCORE") {
    return item.averageScore !== null
      ? `${item.averageScore.toFixed(1)} 分`
      : "-";
  }
  if (type === "FAVORITE") return `${item.favoriteCount} 收藏`;
  if (type === "DANMAKU") return `${item.danmakuCount} 弹幕`;
  return `热度 ${Math.round(item.hotScore)}`;
}

/** 排行榜缓存 O(1) 刷新与多维度实时榜单预览卡片 */
export function RankingPreviewCard() {
  const [rankingType, setRankingType] = useState<AnimeRankingType>("HOT");
  const [categoryId, setCategoryId] = useState<string | undefined>(undefined);

  const categoriesQuery = useQuery({
    queryKey: ["admin", "categories", "public-options"],
    queryFn: () => publicCategoryApi.listCategories(),
    staleTime: 5 * 60_000,
  });

  const rankingQuery = useQuery({
    queryKey: ["admin", "rankings", "preview", { rankingType, categoryId }],
    queryFn: () =>
      publicRankingApi.getAnimeRanking({
        type: rankingType,
        categoryId,
        limit: 20,
      }),
    placeholderData: keepPreviousData,
  });

  const evictMutation = useMutation({
    mutationFn: () => adminRankingApi.evictRankingCache(),
    onSuccess() {
      toast.success("已刷新全站排行榜缓存，正在拉取最新榜单");
      return adminQueryClient.invalidateQueries({
        queryKey: ["admin", "rankings"],
      });
    },
  });

  const lastManualEvict = evictMutation.data;
  const isSwitching = rankingQuery.isPlaceholderData;
  const displayedType = rankingQuery.data?.type ?? rankingType;
  const displayedCategoryId = rankingQuery.data?.categoryId ?? null;
  const items = rankingQuery.isError ? [] : (rankingQuery.data?.items ?? []);

  return (
    <motion.section
      initial={{ opacity: 0, y: 8 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ duration: 0.24, delay: 0.08, ease: [0.22, 1, 0.36, 1] }}
      className="admin-card space-y-5 rounded-2xl p-6"
    >
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-2.5">
          <div className="flex size-8 items-center justify-center rounded-lg bg-amber-500/12 text-amber-600 dark:text-amber-400">
            <Trophy className="size-4" />
          </div>
          <h2 className="font-display text-base font-semibold">
            排行榜缓存与预览
          </h2>
        </div>

        <Button
          type="button"
          variant="outline"
          size="sm"
          disabled={evictMutation.isPending}
          onClick={() => evictMutation.mutate()}
        >
          <RefreshCw
            className={`mr-1.5 size-3.5 ${evictMutation.isPending ? "animate-spin" : ""}`}
          />
          刷新榜单缓存
        </Button>
      </div>

      {lastManualEvict && (
        <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-border/70 bg-muted/35 px-3.5 py-2 text-xs text-muted-foreground">
          <span>
            上次手动刷新代次：
            <strong className="font-mono text-foreground">
              {lastManualEvict.cacheVersion.slice(0, 12)}
            </strong>
          </span>
          <span className="font-mono">
            刷新于 {formatDateTime(lastManualEvict.evictedAt)}
          </span>
        </div>
      )}

      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="inline-flex flex-wrap items-center rounded-lg border border-border/80 bg-muted/45 p-0.5">
          {ANIME_RANKING_TYPES.map((type) => {
            const active = rankingType === type;
            return (
              <button
                key={type}
                type="button"
                onClick={() => setRankingType(type)}
                className={cn(
                  "relative rounded-md px-3.5 py-1.5 text-[13px] font-medium transition-colors",
                  active
                    ? "text-foreground"
                    : "text-muted-foreground hover:text-foreground",
                )}
              >
                {active && (
                  <motion.span
                    layoutId="search-ops-ranking-tab"
                    transition={{ type: "spring", stiffness: 420, damping: 32 }}
                    className="absolute inset-0 rounded-md bg-card shadow-xs ring-1 ring-border/70"
                  />
                )}
                <span className="relative z-10">
                  {ANIME_RANKING_TYPE_LABELS[type]}
                </span>
              </button>
            );
          })}
        </div>

        <div className="flex items-center gap-2.5">
          <Select
            value={categoryId ?? ALL_CATEGORY}
            onValueChange={(value) =>
              setCategoryId(value === ALL_CATEGORY ? undefined : value)
            }
          >
            <SelectTrigger className="h-9 w-40">
              <SelectValue placeholder="全部分类" />
            </SelectTrigger>
            <SelectContent>
              <SelectItem value={ALL_CATEGORY}>全部分类</SelectItem>
              {(categoriesQuery.data ?? []).map((cat) => (
                <SelectItem key={cat.id} value={cat.id}>
                  {cat.name}
                </SelectItem>
              ))}
            </SelectContent>
          </Select>

          {isSwitching ? (
            <span className="hidden text-xs text-muted-foreground sm:inline">
              正在切换榜单...
            </span>
          ) : (
            rankingQuery.data?.updatedAt && (
              <span className="hidden font-mono text-xs text-muted-foreground sm:inline">
                快照：{formatDateTime(rankingQuery.data.updatedAt)}
              </span>
            )
          )}
        </div>
      </div>

      <div className="min-h-[320px]">
        <motion.div
          key={`${displayedType}-${displayedCategoryId ?? "all"}`}
          initial={{ opacity: 0, y: 6 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.2, ease: [0.22, 1, 0.36, 1] }}
        >
          {rankingQuery.isLoading || (isSwitching && items.length === 0) ? (
            <div className="space-y-2.5">
              {Array.from({ length: 5 }, (_, idx) => `rank-sk-${idx}`).map(
                (key) => (
                  <Skeleton key={key} className="h-14 rounded-lg" />
                ),
              )}
            </div>
          ) : rankingQuery.isError ? (
            <div className="flex items-center justify-between rounded-lg border border-border/70 p-4 text-sm text-muted-foreground">
              <span>
                {getErrorMessage(rankingQuery.error, "加载排行榜失败")}
              </span>
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={() => void rankingQuery.refetch()}
              >
                重试
              </Button>
            </div>
          ) : items.length === 0 ? (
            <div className="rounded-lg border border-dashed border-border/80 py-14 text-center text-sm text-muted-foreground">
              当前维度与分类条件下暂无上榜番剧
            </div>
          ) : (
            <div
              inert={isSwitching}
              aria-busy={isSwitching}
              className={cn(
                "divide-y divide-border/60 rounded-xl border border-border/75 transition-opacity",
                isSwitching
                  ? "pointer-events-none opacity-50"
                  : rankingQuery.isFetching && "opacity-65",
              )}
            >
              {items.map((item) => (
                <Link
                  key={item.id}
                  to={`/animes/${item.id}`}
                  className="flex items-center gap-3.5 px-4 py-2.5 transition-colors hover:bg-primary/[0.03] dark:hover:bg-primary/[0.06]"
                >
                  <span
                    className={cn(
                      "flex size-7 shrink-0 items-center justify-center rounded-md border font-mono text-xs font-semibold",
                      getRankBadgeClass(item.rank),
                    )}
                  >
                    {item.rank}
                  </span>

                  {item.coverUrl ? (
                    <img
                      src={item.coverUrl}
                      alt={item.title}
                      className="h-11 w-8 shrink-0 rounded object-cover ring-1 ring-border/60"
                    />
                  ) : (
                    <div className="flex h-11 w-8 shrink-0 items-center justify-center rounded bg-muted text-muted-foreground">
                      <Tv className="size-3.5" />
                    </div>
                  )}

                  <div className="min-w-0 flex-1">
                    <p className="truncate text-sm font-medium text-foreground">
                      {item.title}
                    </p>
                    <p className="mt-0.5 truncate text-[13px] text-muted-foreground">
                      {[
                        item.category?.name ?? null,
                        `${item.publishedEpisodeCount}${item.totalEpisodes ? `/${item.totalEpisodes}` : ""} 集`,
                      ]
                        .filter(Boolean)
                        .join(" · ")}
                    </p>
                  </div>

                  <div className="flex shrink-0 items-center gap-4 font-mono text-sm">
                    {item.averageScore !== null &&
                      displayedType !== "SCORE" && (
                        <span className="hidden items-center gap-1 text-amber-600 sm:inline-flex dark:text-amber-400">
                          <Star className="size-3.5 fill-current" />
                          {item.averageScore.toFixed(1)}
                        </span>
                      )}
                    <span className="font-medium text-foreground">
                      {formatRankingMetric(item, displayedType)}
                    </span>
                  </div>
                </Link>
              ))}
            </div>
          )}
        </motion.div>
      </div>
    </motion.section>
  );
}
