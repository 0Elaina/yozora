import type { UseQueryResult } from "@tanstack/react-query";
import {
  type AnimeStats,
  type FileStats,
  formatFileSize,
  type InteractionStats,
  type UserStats,
} from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import { Skeleton } from "@yozora/ui/components/skeleton";
import {
  ArrowUpRight,
  HardDrive,
  type LucideIcon,
  MessagesSquare,
  Tv,
  Users,
} from "lucide-react";
import { motion } from "motion/react";
import type { ReactNode } from "react";
import { Link } from "react-router";

interface KpiCardShellProps {
  index: number;
  title: string;
  to: string;
  icon: LucideIcon;
  iconClass: string;
  isLoading: boolean;
  isError: boolean;
  onRetry: () => void;
  children: ReactNode;
}

function KpiCardShell({
  index,
  title,
  to,
  icon: Icon,
  iconClass,
  isLoading,
  isError,
  onRetry,
  children,
}: KpiCardShellProps) {
  return (
    <motion.article
      initial={{ opacity: 0, y: 10 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{
        duration: 0.24,
        delay: index * 0.04,
        ease: [0.22, 1, 0.36, 1],
      }}
      className="flex flex-col justify-between rounded-xl border border-border/80 bg-card p-5 transition-colors hover:border-primary/35"
    >
      <div className="flex items-center justify-between gap-2">
        <div className="flex items-center gap-2.5">
          <div
            className={`flex size-8.5 items-center justify-center rounded-lg ${iconClass}`}
          >
            <Icon className="size-4" />
          </div>
          <span className="text-sm font-medium text-muted-foreground">
            {title}
          </span>
        </div>
        <Link
          to={to}
          aria-label={`前往${title}`}
          className="rounded-md p-1 text-muted-foreground/70 transition-colors hover:bg-muted hover:text-primary"
        >
          <ArrowUpRight className="size-4" />
        </Link>
      </div>

      <div className="mt-4">
        {isLoading ? (
          <div className="space-y-2.5">
            <Skeleton className="h-8 w-28" />
            <Skeleton className="h-4 w-full" />
          </div>
        ) : isError ? (
          <div className="flex items-center justify-between gap-2 pt-1 text-xs text-muted-foreground">
            <span>统计加载失败</span>
            <Button type="button" variant="outline" size="sm" onClick={onRetry}>
              重试
            </Button>
          </div>
        ) : (
          children
        )}
      </div>
    </motion.article>
  );
}

export interface DashboardKpiGridProps {
  userQuery: UseQueryResult<UserStats>;
  animeQuery: UseQueryResult<AnimeStats>;
  fileQuery: UseQueryResult<FileStats>;
  interactionQuery: UseQueryResult<InteractionStats>;
}

/** 后台概览四领域核心 KPI 指标卡网格（单域独立降级可重试） */
export function DashboardKpiGrid({
  userQuery,
  animeQuery,
  fileQuery,
  interactionQuery,
}: DashboardKpiGridProps) {
  const u = userQuery.data;
  const a = animeQuery.data;
  const f = fileQuery.data;
  const inter = interactionQuery.data;

  const playablePercent =
    a && a.publishedEpisodes > 0
      ? Math.round((a.playableEpisodes / a.publishedEpisodes) * 100)
      : 0;

  const visibleInteractions = inter
    ? inter.normalDanmakus + inter.normalReviews + inter.normalComments
    : 0;
  const restrictedInteractions = inter
    ? inter.hiddenDanmakus + inter.blockedReviews + inter.blockedComments
    : 0;

  return (
    <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
      <KpiCardShell
        index={0}
        title="普通用户"
        to="/users"
        icon={Users}
        iconClass="bg-primary/12 text-primary"
        isLoading={userQuery.isLoading}
        isError={userQuery.isError}
        onRetry={() => void userQuery.refetch()}
      >
        {u && (
          <div className="space-y-2.5">
            <div className="flex items-baseline gap-2">
              <span className="font-mono text-2xl font-semibold tracking-tight">
                {u.totalUsers.toLocaleString()}
              </span>
              <Badge
                variant="outline"
                className="border-emerald-500/35 bg-emerald-500/10 font-mono text-[11px] text-emerald-700 dark:text-emerald-400"
              >
                今日 +{u.todayNewUsers}
              </Badge>
            </div>
            <p className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-muted-foreground">
              <span>正常 {u.activeUsers}</span>
              <span>封禁 {u.bannedUsers}</span>
              <span>停用 {u.disabledUsers}</span>
            </p>
          </div>
        )}
      </KpiCardShell>

      <KpiCardShell
        index={1}
        title="番剧与播放"
        to="/animes"
        icon={Tv}
        iconClass="bg-sky-500/12 text-sky-600 dark:text-sky-400"
        isLoading={animeQuery.isLoading}
        isError={animeQuery.isError}
        onRetry={() => void animeQuery.refetch()}
      >
        {a && (
          <div className="space-y-2.5">
            <div className="flex items-baseline gap-2">
              <span className="font-mono text-2xl font-semibold tracking-tight">
                {a.publishedAnimes.toLocaleString()}
              </span>
              <span className="font-mono text-xs text-muted-foreground">
                / {a.totalAnimes} 部上架
              </span>
            </div>
            <p className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-muted-foreground">
              <span>连载 {a.airingAnimes}</span>
              <span>
                可播分集 {a.playableEpisodes}/{a.publishedEpisodes} (
                {playablePercent}%)
              </span>
            </p>
          </div>
        )}
      </KpiCardShell>

      <KpiCardShell
        index={2}
        title="文件与存储"
        to="/videos"
        icon={HardDrive}
        iconClass="bg-violet-500/12 text-violet-600 dark:text-violet-400"
        isLoading={fileQuery.isLoading}
        isError={fileQuery.isError}
        onRetry={() => void fileQuery.refetch()}
      >
        {f && (
          <div className="space-y-2.5">
            <div className="flex items-baseline gap-2">
              <span className="font-mono text-2xl font-semibold tracking-tight">
                {formatFileSize(f.totalAvailableBytes)}
              </span>
            </div>
            <p className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-muted-foreground">
              <span>
                已绑 {f.boundFiles}/{f.availableFiles} 文件
              </span>
              <span>图 {f.imageFiles}</span>
              <span>视 {f.videoFiles}</span>
            </p>
          </div>
        )}
      </KpiCardShell>

      <KpiCardShell
        index={3}
        title="社区互动"
        to="/comments"
        icon={MessagesSquare}
        iconClass="bg-emerald-500/12 text-emerald-600 dark:text-emerald-400"
        isLoading={interactionQuery.isLoading}
        isError={interactionQuery.isError}
        onRetry={() => void interactionQuery.refetch()}
      >
        {inter && (
          <div className="space-y-2.5">
            <div className="flex items-baseline gap-2">
              <span className="font-mono text-2xl font-semibold tracking-tight">
                {visibleInteractions.toLocaleString()}
              </span>
              {restrictedInteractions > 0 && (
                <Badge
                  variant="secondary"
                  className="font-mono text-[11px] font-normal"
                >
                  已治理 {restrictedInteractions}
                </Badge>
              )}
            </div>
            <p className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-muted-foreground">
              <span>收藏 {inter.totalFavorites}</span>
              <span>弹幕 {inter.normalDanmakus}</span>
              <span>评价 {inter.normalReviews}</span>
              <span>评论 {inter.normalComments}</span>
            </p>
          </div>
        )}
      </KpiCardShell>
    </div>
  );
}
