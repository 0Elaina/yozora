import { useQuery } from "@tanstack/react-query";
import type { ReindexTaskStatus } from "@yozora/shared";
import { useEffect, useRef, useState } from "react";
import { toast } from "sonner";
import { AdminPageHeader } from "@/components/AdminPageHeader";
import { adminQueryClient, adminSearchApi } from "@/lib/client";
import { IndexStatusCard } from "./components/IndexStatusCard";
import { ManualSyncCard } from "./components/ManualSyncCard";
import { RankingPreviewCard } from "./components/RankingPreviewCard";

const REINDEX_POLL_INTERVAL_MS = 3_000;
const REINDEX_TRACK_TIMEOUT_MS = 30_000;

/** 管理端搜索索引与排行榜运维页 */
export function SearchOpsPage() {
  const [trackedTaskId, setTrackedTaskId] = useState<string | null>(null);
  const trackedTaskIdRef = useRef<string | null>(null);
  trackedTaskIdRef.current = trackedTaskId;

  const statusQuery = useQuery({
    queryKey: ["admin", "search", "status"],
    queryFn: () => adminSearchApi.getIndexStatus(),
    refetchOnMount: "always",
    refetchInterval(query) {
      const last = query.state.data?.lastReindex;
      if (last?.status === "RUNNING") {
        return REINDEX_POLL_INTERVAL_MS;
      }
      const tracked = trackedTaskIdRef.current;
      if (tracked && last?.taskId !== tracked) {
        return REINDEX_POLL_INTERVAL_MS;
      }
      return false;
    },
  });

  const statusData = statusQuery.isError ? undefined : statusQuery.data;
  const lastReindex = statusData?.lastReindex ?? null;
  const prevStatusRef = useRef<ReindexTaskStatus | undefined>(undefined);

  // 触发后若在有界窗口内状态接口仍未返回对应 taskId，自动停止跟踪兜底
  useEffect(() => {
    if (!trackedTaskId || lastReindex?.taskId === trackedTaskId) return;
    const timer = window.setTimeout(() => {
      setTrackedTaskId((prev) => (prev === trackedTaskId ? null : prev));
    }, REINDEX_TRACK_TIMEOUT_MS);
    return () => window.clearTimeout(timer);
  }, [trackedTaskId, lastReindex?.taskId]);

  useEffect(() => {
    if (!lastReindex) return;

    if (trackedTaskId) {
      if (lastReindex.taskId !== trackedTaskId) return;
      if (lastReindex.status === "SUCCEEDED") {
        setTrackedTaskId(null);
        prevStatusRef.current = "SUCCEEDED";
        toast.success("番剧索引全量重建完成，已切换别名");
        void adminQueryClient.invalidateQueries({
          queryKey: ["admin", "rankings"],
        });
      } else if (lastReindex.status === "FAILED") {
        setTrackedTaskId(null);
        prevStatusRef.current = "FAILED";
        toast.error("番剧索引全量重建失败，请查看错误详情");
      } else {
        prevStatusRef.current = lastReindex.status;
      }
      return;
    }

    const prev = prevStatusRef.current;
    prevStatusRef.current = lastReindex.status;
    if (prev === "RUNNING" && lastReindex.status === "SUCCEEDED") {
      toast.success("番剧索引全量重建完成，已切换别名");
      void adminQueryClient.invalidateQueries({
        queryKey: ["admin", "rankings"],
      });
    } else if (prev === "RUNNING" && lastReindex.status === "FAILED") {
      toast.error("番剧索引全量重建失败，请查看错误详情");
    }
  }, [lastReindex, trackedTaskId]);

  return (
    <div className="space-y-6">
      <AdminPageHeader title="搜索与榜单运维" />

      <div className="grid gap-6 xl:grid-cols-12 xl:items-stretch">
        <div className="xl:col-span-7">
          <IndexStatusCard
            statusData={statusData}
            isTrackingReindex={Boolean(trackedTaskId)}
            isLoading={statusQuery.isLoading}
            isError={statusQuery.isError}
            error={statusQuery.error}
            isFetching={statusQuery.isFetching}
            onReindexTriggered={setTrackedTaskId}
            onRefetch={() => void statusQuery.refetch()}
          />
        </div>
        <div className="xl:col-span-5">
          <ManualSyncCard />
        </div>
      </div>

      <RankingPreviewCard />
    </div>
  );
}
