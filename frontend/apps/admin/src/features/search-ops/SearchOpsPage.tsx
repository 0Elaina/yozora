import { useQuery } from "@tanstack/react-query";
import type { ReindexTaskStatus } from "@yozora/shared";
import { useEffect, useRef } from "react";
import { toast } from "sonner";
import { adminQueryClient, adminSearchApi } from "@/lib/client";
import { IndexStatusCard } from "./components/IndexStatusCard";
import { ManualSyncCard } from "./components/ManualSyncCard";
import { RankingPreviewCard } from "./components/RankingPreviewCard";

const REINDEX_POLL_INTERVAL_MS = 3_000;

/** 管理端搜索索引与排行榜运维页 */
export function SearchOpsPage() {
  const statusQuery = useQuery({
    queryKey: ["admin", "search", "status"],
    queryFn: () => adminSearchApi.getIndexStatus(),
    refetchInterval(query) {
      return query.state.data?.lastReindex?.status === "RUNNING"
        ? REINDEX_POLL_INTERVAL_MS
        : false;
    },
  });

  const statusData = statusQuery.isError ? undefined : statusQuery.data;
  const currentStatus = statusData?.lastReindex?.status;
  const prevStatusRef = useRef<ReindexTaskStatus | undefined>(undefined);

  useEffect(() => {
    if (!currentStatus) return;
    const prev = prevStatusRef.current;
    prevStatusRef.current = currentStatus;
    if (prev === "RUNNING" && currentStatus === "SUCCEEDED") {
      toast.success("番剧索引全量重建完成，已自动切换别名并刷新榜单缓存");
      void adminQueryClient.invalidateQueries({
        queryKey: ["admin", "rankings"],
      });
    } else if (prev === "RUNNING" && currentStatus === "FAILED") {
      toast.error("番剧索引全量重建失败，请查看错误详情");
    }
  }, [currentStatus]);

  return (
    <div className="space-y-5">
      <div className="space-y-1">
        <h1 className="font-display text-2xl font-semibold tracking-tight">
          搜索与榜单运维
        </h1>
        <p className="text-sm text-muted-foreground">
          监控番剧 Elasticsearch
          索引状态、执行零停机全量重建与手动同步，并管理全站排行榜缓存
        </p>
      </div>

      <IndexStatusCard
        statusData={statusData}
        isLoading={statusQuery.isLoading}
        isError={statusQuery.isError}
        error={statusQuery.error}
        isFetching={statusQuery.isFetching}
        onRefetch={() => void statusQuery.refetch()}
      />

      <ManualSyncCard />

      <RankingPreviewCard />
    </div>
  );
}
