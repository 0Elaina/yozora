import { useMutation } from "@tanstack/react-query";
import {
  formatDateTime,
  getErrorMessage,
  REINDEX_TASK_STATUS_LABELS,
  type ReindexTaskStatus,
  type SearchIndexStatus,
} from "@yozora/shared";
import { Alert, AlertDescription } from "@yozora/ui/components/alert";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import { Skeleton } from "@yozora/ui/components/skeleton";
import {
  AlertTriangle,
  Database,
  Loader2,
  RefreshCw,
  RotateCw,
} from "lucide-react";
import { motion } from "motion/react";
import { useState } from "react";
import { toast } from "sonner";
import { ConfirmDialog } from "@/components/ConfirmDialog";
import { adminQueryClient, adminSearchApi } from "@/lib/client";

function ReindexStatusBadge({ status }: { status: ReindexTaskStatus }) {
  if (status === "RUNNING") {
    return (
      <Badge
        variant="outline"
        className="gap-1 border-amber-500/40 bg-amber-500/12 text-amber-700 dark:text-amber-300"
      >
        <Loader2 className="size-3 animate-spin" />
        {REINDEX_TASK_STATUS_LABELS[status]} · 3s 轮询
      </Badge>
    );
  }
  if (status === "SUCCEEDED") {
    return (
      <Badge
        variant="outline"
        className="border-emerald-500/35 bg-emerald-500/10 text-emerald-700 dark:text-emerald-400"
      >
        {REINDEX_TASK_STATUS_LABELS[status]}
      </Badge>
    );
  }
  if (status === "FAILED") {
    return (
      <Badge variant="destructive">{REINDEX_TASK_STATUS_LABELS[status]}</Badge>
    );
  }
  return (
    <Badge variant="secondary">{REINDEX_TASK_STATUS_LABELS[status]}</Badge>
  );
}

export interface IndexStatusCardProps {
  statusData?: SearchIndexStatus;
  isTrackingReindex: boolean;
  isLoading: boolean;
  isError: boolean;
  error: unknown;
  isFetching: boolean;
  onReindexTriggered: (taskId: string) => void;
  onRefetch: () => void;
}

/** 番剧 ES 搜索索引实时状态与零停机全量重建卡片 */
export function IndexStatusCard({
  statusData,
  isTrackingReindex,
  isLoading,
  isError,
  error,
  isFetching,
  onReindexTriggered,
  onRefetch,
}: IndexStatusCardProps) {
  const [confirmOpen, setConfirmOpen] = useState(false);

  const reindexMutation = useMutation({
    mutationFn: () => adminSearchApi.triggerReindex(),
    onSuccess(res) {
      setConfirmOpen(false);
      onReindexTriggered(res.taskId);
      toast.success(`全量重建任务已启动（#${res.taskId.slice(0, 8)}）`);
      return adminQueryClient.invalidateQueries({
        queryKey: ["admin", "search", "status"],
      });
    },
  });

  const lastReindex = statusData?.lastReindex ?? null;
  const isRunning = lastReindex?.status === "RUNNING" || isTrackingReindex;

  return (
    <>
      <motion.section
        initial={{ opacity: 0, y: 8 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.24, ease: [0.22, 1, 0.36, 1] }}
        className="admin-card flex h-full flex-col space-y-5 rounded-2xl p-6"
      >
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-2.5">
            <div className="flex size-8 items-center justify-center rounded-lg bg-primary/10 text-primary">
              <Database className="size-4" />
            </div>
            <h2 className="font-display text-base font-semibold">
              Elasticsearch 索引
            </h2>
          </div>

          <div className="flex items-center gap-2">
            <Button
              type="button"
              variant="outline"
              size="sm"
              disabled={isFetching}
              onClick={onRefetch}
            >
              <RefreshCw
                className={`mr-1.5 size-3.5 ${isFetching ? "animate-spin" : ""}`}
              />
              刷新
            </Button>
            <Button
              type="button"
              size="sm"
              disabled={
                isLoading || isError || isRunning || reindexMutation.isPending
              }
              onClick={() => setConfirmOpen(true)}
            >
              <RotateCw className="mr-1.5 size-3.5" />
              {isRunning ? "重建进行中" : "全量重建索引"}
            </Button>
          </div>
        </div>

        {isLoading ? (
          <div className="grid gap-3 sm:grid-cols-3">
            <Skeleton className="h-20 rounded-lg" />
            <Skeleton className="h-20 rounded-lg" />
            <Skeleton className="h-20 rounded-lg" />
          </div>
        ) : isError ? (
          <Alert variant="destructive">
            <AlertTriangle className="size-4" />
            <AlertDescription className="flex items-center justify-between gap-2">
              <span>{getErrorMessage(error, "查询索引状态失败")}</span>
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={onRefetch}
              >
                重试
              </Button>
            </AlertDescription>
          </Alert>
        ) : (
          statusData && (
            <div className="space-y-4">
              <div className="grid gap-3 sm:grid-cols-2">
                <div className="rounded-xl border border-border/70 bg-muted/30 px-4 py-3">
                  <p className="text-xs text-muted-foreground">统一别名</p>
                  <p className="mt-1 font-mono text-sm font-semibold text-foreground">
                    {statusData.alias}
                  </p>
                </div>

                <div className="rounded-xl border border-border/70 bg-muted/30 px-4 py-3">
                  <p className="text-xs text-muted-foreground">已索引文档数</p>
                  <p className="mt-1 font-mono text-xl font-semibold text-foreground">
                    {statusData.documentCount.toLocaleString()}
                  </p>
                </div>
              </div>

              <div className="rounded-xl border border-border/70 bg-muted/30 px-4 py-3">
                <p className="text-xs text-muted-foreground">活跃物理索引</p>
                <div className="mt-2 flex flex-wrap gap-2">
                  {statusData.activeIndices.length > 0 ? (
                    statusData.activeIndices.map((idx) => (
                      <span
                        key={idx}
                        className="inline-block max-w-full break-all rounded-md border border-border/75 bg-card px-2.5 py-1 font-mono text-xs text-foreground"
                      >
                        {idx}
                      </span>
                    ))
                  ) : (
                    <span className="text-sm text-muted-foreground">
                      暂无活跃索引
                    </span>
                  )}
                </div>
              </div>

              {lastReindex && (
                <div className="space-y-3 rounded-xl border border-border/70 bg-muted/20 p-4">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <span className="text-[13px] font-medium text-foreground">
                      最近全量重建任务
                    </span>
                    <ReindexStatusBadge status={lastReindex.status} />
                  </div>

                  {lastReindex.status !== "IDLE" ? (
                    <dl className="grid gap-x-5 gap-y-3 text-sm sm:grid-cols-3">
                      <div className="sm:col-span-3">
                        <dt className="text-xs text-muted-foreground">
                          目标索引
                        </dt>
                        <dd className="mt-0.5 break-all font-mono text-[13px] text-foreground">
                          {lastReindex.targetIndex || "-"}
                        </dd>
                      </div>
                      <div>
                        <dt className="text-xs text-muted-foreground">
                          灌数 / 窗口补刷
                        </dt>
                        <dd className="mt-0.5 font-mono text-[13px] text-foreground">
                          {lastReindex.indexedCount} /{" "}
                          {lastReindex.windowReplayedCount}
                        </dd>
                      </div>
                      <div>
                        <dt className="text-xs text-muted-foreground">
                          开始时间
                        </dt>
                        <dd className="mt-0.5 font-mono text-[13px] text-foreground">
                          {formatDateTime(lastReindex.startedAt)}
                        </dd>
                      </div>
                      <div>
                        <dt className="text-xs text-muted-foreground">
                          结束时间
                        </dt>
                        <dd className="mt-0.5 font-mono text-[13px] text-foreground">
                          {formatDateTime(lastReindex.finishedAt)}
                        </dd>
                      </div>
                    </dl>
                  ) : (
                    <p className="text-sm text-muted-foreground">
                      当前尚未执行过全量重建任务
                    </p>
                  )}

                  {lastReindex.status === "FAILED" &&
                    lastReindex.errorMessage && (
                      <Alert variant="destructive" className="py-2.5">
                        <AlertTriangle className="size-4" />
                        <AlertDescription className="text-xs">
                          {lastReindex.errorMessage}
                        </AlertDescription>
                      </Alert>
                    )}
                </div>
              )}
            </div>
          )
        )}
      </motion.section>

      <ConfirmDialog
        open={confirmOpen}
        onOpenChange={setConfirmOpen}
        title="确认触发番剧索引零停机全量重建？"
        description="系统将创建新物理索引、全量同步所有已上架番剧并补刷窗口期变更，切换别名后自动清理旧索引并联动刷新排行榜缓存。"
        confirmLabel="启动重建"
        submitting={reindexMutation.isPending}
        onConfirm={() => reindexMutation.mutate()}
      />
    </>
  );
}
