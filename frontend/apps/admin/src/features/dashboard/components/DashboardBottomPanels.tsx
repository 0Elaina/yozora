import type { UseQueryResult } from "@tanstack/react-query";
import {
  type AnimeRanking,
  formatDateTime,
  REINDEX_TASK_STATUS_LABELS,
  type SearchIndexStatus,
} from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import { Skeleton } from "@yozora/ui/components/skeleton";
import { ArrowUpRight, Database, Flame, Star, Tv } from "lucide-react";
import { motion } from "motion/react";
import { Link } from "react-router";

export interface DashboardBottomPanelsProps {
  searchStatusQuery: UseQueryResult<SearchIndexStatus>;
  hotRankingQuery: UseQueryResult<AnimeRanking>;
}

/** 仪表盘底部双栏摘要：搜索索引健康 + 综合热度 Top 5 */
export function DashboardBottomPanels({
  searchStatusQuery,
  hotRankingQuery,
}: DashboardBottomPanelsProps) {
  const index = searchStatusQuery.data;
  const hotItems = hotRankingQuery.isError
    ? []
    : (hotRankingQuery.data?.items ?? []);

  return (
    <div className="grid gap-5 lg:grid-cols-12">
      <motion.section
        initial={{ opacity: 0, y: 10 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.26, delay: 0.14, ease: [0.22, 1, 0.36, 1] }}
        className="flex flex-col justify-between rounded-2xl border border-border/65 bg-card p-6 lg:col-span-5"
      >
        <div className="space-y-5">
          <div className="flex items-center justify-between gap-2">
            <div className="flex items-center gap-2">
              <Database className="size-4 text-primary" />
              <h3 className="font-display text-sm font-semibold">搜索索引</h3>
            </div>
            <Link
              to="/search-ops"
              className="inline-flex items-center gap-1 text-[13px] text-muted-foreground transition-colors hover:text-primary"
            >
              运维
              <ArrowUpRight className="size-3.5" />
            </Link>
          </div>

          {searchStatusQuery.isLoading ? (
            <div className="space-y-3">
              <Skeleton className="h-14 w-full rounded-xl" />
              <Skeleton className="h-14 w-full rounded-xl" />
            </div>
          ) : searchStatusQuery.isError ? (
            <div className="flex items-center justify-between rounded-xl border border-border/65 p-4 text-[13px] text-muted-foreground">
              <span>索引状态加载失败</span>
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={() => void searchStatusQuery.refetch()}
              >
                重试
              </Button>
            </div>
          ) : (
            index && (
              <dl className="divide-y divide-border/55 text-[13px]">
                <div className="flex items-center justify-between py-3 first:pt-0">
                  <dt className="text-muted-foreground">文档总数</dt>
                  <dd className="font-mono text-base font-semibold text-foreground">
                    {index.documentCount.toLocaleString()}
                  </dd>
                </div>

                <div className="flex items-center justify-between py-3">
                  <dt className="text-muted-foreground">最近重建</dt>
                  <dd>
                    <Badge
                      variant={
                        index.lastReindex?.status === "FAILED"
                          ? "destructive"
                          : "secondary"
                      }
                    >
                      {index.lastReindex
                        ? REINDEX_TASK_STATUS_LABELS[index.lastReindex.status]
                        : "空闲"}
                    </Badge>
                  </dd>
                </div>

                <div className="space-y-1 py-3 last:pb-0">
                  <dt className="text-muted-foreground">活跃索引</dt>
                  <dd className="truncate font-mono text-xs text-foreground">
                    {index.alias} → {index.activeIndices.join(", ") || "-"}
                  </dd>
                  {index.lastReindex?.finishedAt && (
                    <p className="font-mono text-xs text-muted-foreground">
                      完成于 {formatDateTime(index.lastReindex.finishedAt)}
                    </p>
                  )}
                </div>
              </dl>
            )
          )}
        </div>
      </motion.section>

      <motion.section
        initial={{ opacity: 0, y: 10 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.26, delay: 0.18, ease: [0.22, 1, 0.36, 1] }}
        className="rounded-2xl border border-border/65 bg-card p-6 lg:col-span-7"
      >
        <div className="mb-4 flex items-center justify-between gap-2">
          <div className="flex items-center gap-2">
            <Flame className="size-4 text-amber-500" />
            <h3 className="font-display text-sm font-semibold">
              综合热度 Top 5
            </h3>
          </div>
          <Link
            to="/search-ops"
            className="inline-flex items-center gap-1 text-[13px] text-muted-foreground transition-colors hover:text-primary"
          >
            全部榜单
            <ArrowUpRight className="size-3.5" />
          </Link>
        </div>

        {hotRankingQuery.isLoading ? (
          <div className="space-y-2.5">
            {Array.from({ length: 5 }, (_, idx) => `hot-sk-${idx}`).map((k) => (
              <Skeleton key={k} className="h-12 w-full rounded-xl" />
            ))}
          </div>
        ) : hotRankingQuery.isError ? (
          <div className="flex items-center justify-between rounded-xl border border-border/65 p-4 text-[13px] text-muted-foreground">
            <span>热门榜单加载失败</span>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={() => void hotRankingQuery.refetch()}
            >
              重试
            </Button>
          </div>
        ) : hotItems.length === 0 ? (
          <p className="py-10 text-center text-[13px] text-muted-foreground">
            暂无上榜番剧
          </p>
        ) : (
          <div className="divide-y divide-border/55">
            {hotItems.map((item) => (
              <Link
                key={item.id}
                to={`/animes/${item.id}`}
                className="flex items-center gap-3.5 py-2.5 transition-colors hover:text-primary first:pt-0 last:pb-0"
              >
                <span className="w-5 text-center font-mono text-[13px] font-semibold text-muted-foreground">
                  {item.rank}
                </span>
                {item.coverUrl ? (
                  <img
                    src={item.coverUrl}
                    alt={item.title}
                    className="h-11 w-8 shrink-0 rounded-md object-cover ring-1 ring-border/55"
                  />
                ) : (
                  <div className="flex h-11 w-8 shrink-0 items-center justify-center rounded-md bg-muted text-muted-foreground">
                    <Tv className="size-3.5" />
                  </div>
                )}
                <div className="min-w-0 flex-1">
                  <p className="truncate text-sm font-medium text-foreground">
                    {item.title}
                  </p>
                  <p className="truncate text-xs text-muted-foreground">
                    {item.category?.name ?? "未分类"}
                  </p>
                </div>
                <div className="flex shrink-0 items-center gap-4 font-mono text-[13px]">
                  <span className="inline-flex items-center gap-1 text-amber-600 dark:text-amber-400">
                    <Star className="size-3.5 fill-current" />
                    {item.averageScore !== null
                      ? item.averageScore.toFixed(1)
                      : "-"}
                  </span>
                  <span className="font-medium text-primary">
                    {Math.round(item.hotScore)}
                  </span>
                </div>
              </Link>
            ))}
          </div>
        )}
      </motion.section>
    </div>
  );
}
