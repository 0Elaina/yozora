import { useQuery } from "@tanstack/react-query";
import { Button } from "@yozora/ui/components/button";
import { RefreshCw } from "lucide-react";
import { useState } from "react";
import { AdminPageHeader } from "@/components/AdminPageHeader";
import { adminSearchApi, adminStatsApi, publicRankingApi } from "@/lib/client";
import { DashboardAlertStrip } from "./components/DashboardAlertStrip";
import { DashboardBottomPanels } from "./components/DashboardBottomPanels";
import { DashboardKpiGrid } from "./components/DashboardKpiGrid";
import {
  DashboardTrendCharts,
  type TrendDays,
} from "./components/DashboardTrendCharts";

/** 管理端首页概览仪表盘（并发拉取各领域只读统计与索引/榜单摘要） */
export function DashboardPage() {
  const [days, setDays] = useState<TrendDays>(7);

  const userQuery = useQuery({
    queryKey: ["admin", "stats", "users", days],
    queryFn: () => adminStatsApi.getUserStats(days),
  });

  const animeQuery = useQuery({
    queryKey: ["admin", "stats", "animes"],
    queryFn: () => adminStatsApi.getAnimeStats(),
  });

  const fileQuery = useQuery({
    queryKey: ["admin", "stats", "files"],
    queryFn: () => adminStatsApi.getFileStats(),
  });

  const interactionQuery = useQuery({
    queryKey: ["admin", "stats", "interactions", days],
    queryFn: () => adminStatsApi.getInteractionStats(days),
  });

  const searchStatusQuery = useQuery({
    queryKey: ["admin", "search", "status"],
    queryFn: () => adminSearchApi.getIndexStatus(),
  });

  const hotRankingQuery = useQuery({
    queryKey: ["admin", "rankings", "dashboard-hot"],
    queryFn: () => publicRankingApi.getAnimeRanking({ type: "HOT", limit: 5 }),
  });

  const isAnyFetching =
    userQuery.isFetching ||
    animeQuery.isFetching ||
    fileQuery.isFetching ||
    interactionQuery.isFetching ||
    searchStatusQuery.isFetching ||
    hotRankingQuery.isFetching;

  const handleRefreshAll = () => {
    void Promise.all([
      userQuery.refetch(),
      animeQuery.refetch(),
      fileQuery.refetch(),
      interactionQuery.refetch(),
      searchStatusQuery.refetch(),
      hotRankingQuery.refetch(),
    ]);
  };

  return (
    <div className="space-y-8">
      <AdminPageHeader
        title="概览"
        actions={
          <Button
            type="button"
            variant="outline"
            size="sm"
            disabled={isAnyFetching}
            onClick={handleRefreshAll}
          >
            <RefreshCw
              className={`mr-1.5 size-3.5 ${isAnyFetching ? "animate-spin" : ""}`}
            />
            刷新
          </Button>
        }
      />

      <DashboardAlertStrip
        animeStats={animeQuery.isError ? undefined : animeQuery.data}
        searchStatus={
          searchStatusQuery.isError ? undefined : searchStatusQuery.data
        }
      />

      <DashboardKpiGrid
        userQuery={userQuery}
        animeQuery={animeQuery}
        fileQuery={fileQuery}
        interactionQuery={interactionQuery}
      />

      <DashboardTrendCharts
        days={days}
        onDaysChange={setDays}
        userQuery={userQuery}
        interactionQuery={interactionQuery}
      />

      <DashboardBottomPanels
        searchStatusQuery={searchStatusQuery}
        hotRankingQuery={hotRankingQuery}
      />
    </div>
  );
}
