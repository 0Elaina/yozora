import type { UseQueryResult } from "@tanstack/react-query";
import {
  type AnimeStats,
  type FileStats,
  formatFileSize,
  type InteractionStats,
  type UserStats,
} from "@yozora/shared";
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
      initial={{ opacity: 0, y: 8 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{
        duration: 0.24,
        delay: index * 0.04,
        ease: [0.22, 1, 0.36, 1],
      }}
      className="flex flex-col justify-between rounded-2xl border border-border/65 bg-card p-6 transition-colors hover:border-primary/35"
    >
      <div className="flex items-center justify-between gap-2">
        <div className="flex items-center gap-2.5">
          <div
            className={`flex size-8 items-center justify-center rounded-lg ${iconClass}`}
          >
            <Icon className="size-4" />
          </div>
          <span className="text-[13px] font-medium text-muted-foreground">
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

      <div className="mt-5">
        {isLoading ? (
          <div className="space-y-2.5">
            <Skeleton className="h-8 w-28" />
            <Skeleton className="h-4 w-3/4" />
          </div>
        ) : isError ? (
          <div className="flex items-center justify-between gap-2 pt-1 text-[13px] text-muted-foreground">
            <span>加载失败</span>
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

/** 后台概览四领域核心 KPI 指标卡网格（聚焦主指标与单行精简副文） */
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

  return (
    <div className="grid gap-5 sm:grid-cols-2 xl:grid-cols-4">
      <KpiCardShell
        index={0}
        title="用户总量"
        to="/users"
        icon={Users}
        iconClass="bg-primary/10 text-primary"
        isLoading={userQuery.isLoading}
        isError={userQuery.isError}
        onRetry={() => void userQuery.refetch()}
      >
        {u && (
          <div className="space-y-2">
            <div className="flex items-baseline gap-2.5">
              <span className="font-mono text-2xl font-semibold text-foreground">
                {u.totalUsers.toLocaleString()}
              </span>
              <span className="font-mono text-xs font-medium text-emerald-600 dark:text-emerald-400">
                今日 +{u.todayNewUsers}
              </span>
            </div>
            <p className="text-[13px] text-muted-foreground">
              正常 {u.activeUsers} · 封禁 {u.bannedUsers}
            </p>
          </div>
        )}
      </KpiCardShell>

      <KpiCardShell
        index={1}
        title="已上架番剧"
        to="/animes"
        icon={Tv}
        iconClass="bg-sky-500/10 text-sky-600 dark:text-sky-400"
        isLoading={animeQuery.isLoading}
        isError={animeQuery.isError}
        onRetry={() => void animeQuery.refetch()}
      >
        {a && (
          <div className="space-y-2">
            <div className="flex items-baseline gap-2">
              <span className="font-mono text-2xl font-semibold text-foreground">
                {a.publishedAnimes.toLocaleString()}
              </span>
              <span className="font-mono text-xs text-muted-foreground">
                / {a.totalAnimes} 部
              </span>
            </div>
            <p className="text-[13px] text-muted-foreground">
              连载 {a.airingAnimes} · 可播率 {playablePercent}%
            </p>
          </div>
        )}
      </KpiCardShell>

      <KpiCardShell
        index={2}
        title="存储占用"
        to="/videos"
        icon={HardDrive}
        iconClass="bg-violet-500/10 text-violet-600 dark:text-violet-400"
        isLoading={fileQuery.isLoading}
        isError={fileQuery.isError}
        onRetry={() => void fileQuery.refetch()}
      >
        {f && (
          <div className="space-y-2">
            <span className="block font-mono text-2xl font-semibold text-foreground">
              {formatFileSize(f.totalAvailableBytes)}
            </span>
            <p className="text-[13px] text-muted-foreground">
              已绑 {f.boundFiles} / {f.availableFiles} 个文件
            </p>
          </div>
        )}
      </KpiCardShell>

      <KpiCardShell
        index={3}
        title="可见互动"
        to="/comments"
        icon={MessagesSquare}
        iconClass="bg-emerald-500/10 text-emerald-600 dark:text-emerald-400"
        isLoading={interactionQuery.isLoading}
        isError={interactionQuery.isError}
        onRetry={() => void interactionQuery.refetch()}
      >
        {inter && (
          <div className="space-y-2">
            <span className="block font-mono text-2xl font-semibold text-foreground">
              {visibleInteractions.toLocaleString()}
            </span>
            <p className="text-[13px] text-muted-foreground">
              弹幕 {inter.normalDanmakus} · 评论 {inter.normalComments} · 评价{" "}
              {inter.normalReviews}
            </p>
          </div>
        )}
      </KpiCardShell>
    </div>
  );
}
