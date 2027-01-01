import type { AnimeStats, SearchIndexStatus } from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { cn } from "@yozora/ui/lib/utils";
import { AlertTriangle, ArrowUpRight, Loader2 } from "lucide-react";
import { AnimatePresence, motion } from "motion/react";
import { Link } from "react-router";

interface AlertItem {
  key: string;
  to: string;
  label: string;
  tone: "destructive" | "warning";
  spinning?: boolean;
}

/** 仪表盘顶部条件式异常与在途任务提醒条（无异常时不占位） */
export function DashboardAlertStrip({
  animeStats,
  searchStatus,
}: {
  animeStats?: AnimeStats;
  searchStatus?: SearchIndexStatus;
}) {
  const alerts: AlertItem[] = [];

  if (animeStats?.failedVideos) {
    alerts.push({
      key: "failed-videos",
      to: "/videos?status=FAILED",
      label: `${animeStats.failedVideos} 条视频转码失败`,
      tone: "destructive",
    });
  }
  if (animeStats?.failedExternalSyncs) {
    alerts.push({
      key: "failed-syncs",
      to: "/anime-sync",
      label: `${animeStats.failedExternalSyncs} 部番剧外源追更失败`,
      tone: "destructive",
    });
  }
  if (searchStatus?.lastReindex?.status === "FAILED") {
    alerts.push({
      key: "failed-reindex",
      to: "/search-ops",
      label: "最近一次 ES 全量重建失败",
      tone: "destructive",
    });
  }
  if (animeStats?.processingVideos) {
    alerts.push({
      key: "processing-videos",
      to: "/videos?status=PROCESSING",
      label: `${animeStats.processingVideos} 条视频正在转码`,
      tone: "warning",
      spinning: true,
    });
  }

  return (
    <AnimatePresence initial={false}>
      {alerts.length > 0 && (
        <motion.div
          initial={{ opacity: 0, y: -6 }}
          animate={{ opacity: 1, y: 0 }}
          exit={{ opacity: 0, y: -6 }}
          transition={{ duration: 0.22, ease: [0.22, 1, 0.36, 1] }}
          className="flex flex-wrap items-center gap-2 rounded-xl border border-amber-500/35 bg-amber-500/8 px-4 py-3"
        >
          <span className="inline-flex items-center gap-1.5 text-xs font-medium text-amber-800 dark:text-amber-300">
            <AlertTriangle className="size-3.5 shrink-0" />
            待关注项
          </span>

          {alerts.map((item) => (
            <Link key={item.key} to={item.to}>
              <Badge
                variant="outline"
                className={cn(
                  "gap-1 rounded-full px-2.5 py-1 text-xs font-normal transition-colors",
                  item.tone === "destructive"
                    ? "border-destructive/40 bg-destructive/10 text-destructive hover:bg-destructive/15"
                    : "border-amber-500/40 bg-amber-500/12 text-amber-800 hover:bg-amber-500/20 dark:text-amber-300",
                )}
              >
                {item.spinning && <Loader2 className="size-3 animate-spin" />}
                {item.label}
                <ArrowUpRight className="size-3 opacity-75" />
              </Badge>
            </Link>
          ))}
        </motion.div>
      )}
    </AnimatePresence>
  );
}
