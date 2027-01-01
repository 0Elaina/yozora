import {
  type UseQueryResult,
  useMutation,
  useQuery,
} from "@tanstack/react-query";
import {
  type AdminAnimeDetail,
  API_CODES,
  isApiError,
  type ManageablePublishStatus,
} from "@yozora/shared";
import { Alert, AlertDescription } from "@yozora/ui/components/alert";
import { Button } from "@yozora/ui/components/button";
import { Skeleton } from "@yozora/ui/components/skeleton";
import { StateView } from "@yozora/ui/components/state-view";
import { cn } from "@yozora/ui/lib/utils";
import {
  AlertCircle,
  ArrowDownToLine,
  ArrowLeft,
  ArrowUpFromLine,
  FileText,
  ImageOff,
  ListVideo,
  RefreshCw,
} from "lucide-react";
import { motion } from "motion/react";
import { useEffect, useState } from "react";
import {
  Link,
  NavLink,
  Outlet,
  useBlocker,
  useLocation,
  useParams,
} from "react-router";
import { toast } from "sonner";
import { ConfirmDialog } from "@/components/ConfirmDialog";
import { adminAnimeApi, adminQueryClient } from "@/lib/client";
import {
  BroadcastStatusBadge,
  PublishStatusBadge,
} from "./components/AnimeBadges";

export interface AnimeWorkspaceContext {
  anime: AdminAnimeDetail;
  animeQuery: UseQueryResult<AdminAnimeDetail>;
  setFormDirty: (dirty: boolean) => void;
}

const WORKSPACE_TABS = [
  { to: "", label: "基础资料", icon: FileText, end: true },
  { to: "episodes", label: "分集管理", icon: ListVideo, end: false },
  { to: "sync", label: "外源同步", icon: RefreshCw, end: false },
] as const;

/** 番剧详情工作区壳层：统一拉取最新详情、展示共享页头与子模块 Tab 导航 */
export function AnimeWorkspaceLayout() {
  const { animeId } = useParams();
  const location = useLocation();
  const [formDirty, setFormDirty] = useState(false);
  const [hydratedId, setHydratedId] = useState<string | null>(null);
  const [pendingStatus, setPendingStatus] =
    useState<ManageablePublishStatus | null>(null);

  useEffect(() => {
    void animeId;
    setFormDirty(false);
  }, [animeId]);

  const blocker = useBlocker(
    ({ currentLocation, nextLocation }) =>
      formDirty && currentLocation.pathname !== nextLocation.pathname,
  );

  useEffect(() => {
    if (!formDirty && blocker.state === "blocked") {
      blocker.reset();
    }
  }, [formDirty, blocker]);

  const animeQuery = useQuery({
    queryKey: ["admin", "animes", "detail", animeId],
    queryFn: () => adminAnimeApi.getAnimeDetail(animeId as string),
    enabled: Boolean(animeId),
    staleTime: 0,
    refetchOnMount: "always",
  });

  const fetchedCurrentSuccess =
    Boolean(animeId) &&
    animeQuery.isFetchedAfterMount &&
    animeQuery.isSuccess &&
    animeQuery.data?.id === animeId;
  const isDetailReady = hydratedId === animeId || fetchedCurrentSuccess;

  useEffect(() => {
    if (fetchedCurrentSuccess && animeId) {
      setHydratedId(animeId);
    }
  }, [fetchedCurrentSuccess, animeId]);

  const publishMutation = useMutation({
    mutationFn: (targetStatus: ManageablePublishStatus) =>
      adminAnimeApi.updatePublishStatus(animeId as string, targetStatus),
    onSuccess(_data, targetStatus) {
      void adminQueryClient.invalidateQueries({
        queryKey: ["admin", "animes"],
      });
      toast.success(targetStatus === "PUBLISHED" ? "番剧已上架" : "番剧已下架");
    },
    onSettled() {
      setPendingStatus(null);
    },
  });

  if (!animeId || !isDetailReady) {
    const initialFailed =
      !animeId ||
      animeQuery.isPaused ||
      (animeQuery.isFetchedAfterMount && !animeQuery.isFetching);
    if (!initialFailed) {
      return (
        <div className="space-y-6">
          <Skeleton className="h-8 w-56" />
          <Skeleton className="h-10 w-64" />
          <div className="grid gap-6 lg:grid-cols-3">
            <Skeleton className="h-96 rounded-2xl lg:col-span-2" />
            <Skeleton className="h-96 rounded-2xl" />
          </div>
        </div>
      );
    }

    const notFound =
      isApiError(animeQuery.error) &&
      animeQuery.error.code === API_CODES.ANIME_NOT_FOUND;
    return (
      <StateView
        icon={<AlertCircle className="size-5" />}
        title={notFound ? "番剧不存在或已删除" : "加载番剧资料失败"}
        description={notFound ? "请返回番剧列表查看其他条目" : "请稍后重试"}
        action={
          <div className="flex items-center gap-2">
            <Button variant="outline" asChild>
              <Link to="/animes">返回番剧列表</Link>
            </Button>
            {!notFound && animeId && (
              <Button onClick={() => void animeQuery.refetch()}>
                重新加载
              </Button>
            )}
          </div>
        }
      />
    );
  }

  const anime = animeQuery.data;
  if (!anime) return null;

  const isPublished = anime.publishStatus === "PUBLISHED";
  const publishDisabled =
    formDirty ||
    animeQuery.isFetching ||
    animeQuery.isError ||
    animeQuery.isPaused ||
    publishMutation.isPending;

  const handleRequestPublish = (targetStatus: ManageablePublishStatus) => {
    if (targetStatus === "PUBLISHED" && !anime.coverFileId) {
      toast.error("上架前请先上传并保存封面图");
      return;
    }
    setPendingStatus(targetStatus);
  };

  const outletContext: AnimeWorkspaceContext = {
    anime,
    animeQuery,
    setFormDirty,
  };

  return (
    <motion.div
      key={`workspace-${anime.id}`}
      initial={{ opacity: 0, y: 10 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ duration: 0.26, ease: [0.22, 1, 0.36, 1] }}
      className="space-y-6"
    >
      <section className="admin-card overflow-hidden rounded-2xl">
        <div className="flex flex-wrap items-center justify-between gap-4 px-6 pt-5 pb-4">
          <div className="flex min-w-0 items-center gap-4">
            {anime.coverUrl ? (
              <img
                src={anime.coverUrl}
                alt={anime.title}
                className="h-14 w-10.5 shrink-0 rounded-lg border border-border/60 bg-muted object-cover"
              />
            ) : (
              <div className="flex h-14 w-10.5 shrink-0 items-center justify-center rounded-lg border border-dashed border-border/80 bg-muted/40 text-muted-foreground">
                <ImageOff className="size-4" />
              </div>
            )}
            <div className="min-w-0 space-y-1">
              <div className="flex flex-wrap items-center gap-2">
                <h1 className="truncate font-display text-xl font-semibold text-foreground">
                  {anime.title}
                </h1>
                <PublishStatusBadge status={anime.publishStatus} />
                <BroadcastStatusBadge status={anime.broadcastStatus} />
              </div>
              {anime.originalTitle && (
                <p className="truncate text-sm text-muted-foreground">
                  {anime.originalTitle}
                </p>
              )}
            </div>
          </div>

          <div className="flex items-center gap-2">
            {formDirty && !animeQuery.isError && !animeQuery.isPaused && (
              <span className="text-xs text-muted-foreground">
                有未保存修改
              </span>
            )}
            <Button variant="ghost" size="sm" asChild>
              <Link to="/animes">
                <ArrowLeft className="mr-1.5 size-3.5" />
                返回列表
              </Link>
            </Button>
            {isPublished ? (
              <Button
                type="button"
                variant="outline"
                size="sm"
                disabled={publishDisabled}
                onClick={() => handleRequestPublish("OFFLINE")}
              >
                <ArrowDownToLine className="mr-1.5 size-3.5" />
                下架
              </Button>
            ) : (
              <Button
                type="button"
                size="sm"
                disabled={publishDisabled}
                onClick={() => handleRequestPublish("PUBLISHED")}
              >
                <ArrowUpFromLine className="mr-1.5 size-3.5" />
                上架
              </Button>
            )}
          </div>
        </div>

        <nav
          aria-label="番剧工作区导航"
          className="flex items-center gap-1 border-t border-border/60 bg-muted/25 px-4"
        >
          {WORKSPACE_TABS.map(({ to, label, icon: Icon, end }) => (
            <NavLink
              key={label}
              to={to}
              end={end}
              className={({ isActive }) =>
                cn(
                  "relative inline-flex items-center gap-2 px-4 py-3 text-sm font-medium transition-colors",
                  isActive
                    ? "text-foreground"
                    : "text-muted-foreground hover:text-foreground",
                )
              }
            >
              {({ isActive }) => (
                <>
                  <Icon
                    className={cn(
                      "size-4 transition-colors",
                      isActive && "text-primary",
                    )}
                  />
                  <span>{label}</span>
                  {isActive && (
                    <motion.span
                      layoutId="anime-workspace-tab-indicator"
                      transition={{
                        type: "spring",
                        stiffness: 460,
                        damping: 36,
                      }}
                      className="absolute right-2 bottom-0 left-2 h-0.5 rounded-full bg-primary"
                    />
                  )}
                </>
              )}
            </NavLink>
          ))}
        </nav>
      </section>

      {(animeQuery.isError || animeQuery.isPaused) && (
        <Alert variant="destructive" className="items-center">
          <AlertCircle className="size-4" />
          <AlertDescription className="flex flex-wrap items-center justify-between gap-2">
            <span>
              最新详情刷新失败，当前展示的可能不是最新内容，请重试后再保存
            </span>
            <Button
              type="button"
              variant="outline"
              size="sm"
              disabled={animeQuery.isFetching}
              onClick={() => void animeQuery.refetch()}
            >
              重试
            </Button>
          </AlertDescription>
        </Alert>
      )}

      <motion.div
        key={location.pathname}
        initial={{ opacity: 0, y: 8 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.22, ease: [0.22, 1, 0.36, 1] }}
      >
        <Outlet context={outletContext} />
      </motion.div>

      <ConfirmDialog
        open={Boolean(pendingStatus)}
        onOpenChange={(open) => {
          if (!open) setPendingStatus(null);
        }}
        title={
          pendingStatus === "PUBLISHED"
            ? `确认上架「${anime.title}」？`
            : `确认下架「${anime.title}」？`
        }
        description={
          pendingStatus === "PUBLISHED"
            ? "上架后将在用户端番剧目录与搜索中公开可见。"
            : "下架后用户端将无法访问该番剧及关联分集，可随时重新上架。"
        }
        submitting={publishMutation.isPending}
        onConfirm={() => {
          if (pendingStatus) {
            publishMutation.mutate(pendingStatus);
          }
        }}
      />

      <ConfirmDialog
        open={blocker.state === "blocked"}
        onOpenChange={(open) => {
          if (!open && blocker.state === "blocked") {
            blocker.reset();
          }
        }}
        title="有未保存的基础资料修改"
        description="切换页面将丢弃尚未保存的编辑内容，确认放弃并离开吗？"
        confirmLabel="放弃并离开"
        variant="destructive"
        onConfirm={() => {
          if (blocker.state === "blocked") {
            blocker.proceed();
          }
        }}
      />
    </motion.div>
  );
}
