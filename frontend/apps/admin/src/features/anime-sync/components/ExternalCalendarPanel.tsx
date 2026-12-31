import { useQuery } from "@tanstack/react-query";
import {
  BROADCAST_WEEKDAY_LABELS,
  BROADCAST_WEEKDAYS,
  type BroadcastWeekday,
  type ExternalAnimeCandidate,
  getErrorMessage,
} from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import { Skeleton } from "@yozora/ui/components/skeleton";
import { StateView } from "@yozora/ui/components/state-view";
import { cn } from "@yozora/ui/lib/utils";
import { CalendarDays, CheckSquare, Square } from "lucide-react";
import { AnimatePresence, motion } from "motion/react";
import { useMemo, useState } from "react";
import { adminAnimeSyncApi } from "@/lib/client";
import { ExternalCandidateCard } from "./ExternalCandidateCard";

const SKELETON_KEYS = ["c1", "c2", "c3", "c4", "c5", "c6"] as const;

function getTodayWeekday(): BroadcastWeekday {
  return BROADCAST_WEEKDAYS[(new Date().getDay() + 6) % 7] ?? "MONDAY";
}

export interface ExternalCalendarPanelProps {
  selectedIds: ReadonlySet<string>;
  onToggleSelect: (item: ExternalAnimeCandidate) => void;
  onBatchSelect: (items: ExternalAnimeCandidate[], selected: boolean) => void;
  onPreview: (externalId: string) => void;
}

/** Bangumi 当季每日放送表面板 */
export function ExternalCalendarPanel({
  selectedIds,
  onToggleSelect,
  onBatchSelect,
  onPreview,
}: ExternalCalendarPanelProps) {
  const [activeWeekday, setActiveWeekday] =
    useState<BroadcastWeekday>(getTodayWeekday);

  const calendarQuery = useQuery({
    queryKey: ["admin", "anime-sync", "calendar", "BANGUMI"],
    queryFn: ({ signal }) => adminAnimeSyncApi.getCalendar("BANGUMI", signal),
    staleTime: 5 * 60_000,
  });

  const dayMap = useMemo(() => {
    const map = new Map<BroadcastWeekday, ExternalAnimeCandidate[]>();
    for (const day of calendarQuery.data ?? []) {
      map.set(day.weekday, day.items);
    }
    return map;
  }, [calendarQuery.data]);

  if (calendarQuery.isLoading) {
    return (
      <div className="space-y-4">
        <Skeleton className="h-11 w-full rounded-xl" />
        <div className="grid gap-3.5 md:grid-cols-2">
          {SKELETON_KEYS.map((key) => (
            <Skeleton key={key} className="h-39 rounded-2xl" />
          ))}
        </div>
      </div>
    );
  }

  if (calendarQuery.isError) {
    return (
      <div className="yozora-surface flex items-center justify-between rounded-2xl p-5 text-sm text-muted-foreground">
        <span>{getErrorMessage(calendarQuery.error, "加载放送表失败")}</span>
        <Button
          type="button"
          variant="outline"
          size="sm"
          onClick={() => void calendarQuery.refetch()}
        >
          重试
        </Button>
      </div>
    );
  }

  const currentItems = dayMap.get(activeWeekday) ?? [];
  const selectableItems = currentItems.filter((item) => !item.imported);
  const allSelected =
    selectableItems.length > 0 &&
    selectableItems.every((item) => selectedIds.has(item.externalId));

  return (
    <div className="space-y-4">
      <div
        role="tablist"
        aria-label="放送星期"
        className="yozora-surface flex items-center gap-1 overflow-x-auto rounded-2xl p-1.5"
      >
        {BROADCAST_WEEKDAYS.map((weekday) => {
          const active = activeWeekday === weekday;
          const count = dayMap.get(weekday)?.length ?? 0;
          return (
            <button
              key={weekday}
              type="button"
              role="tab"
              aria-selected={active}
              onClick={() => setActiveWeekday(weekday)}
              className={cn(
                "relative flex shrink-0 items-center gap-1.5 rounded-xl px-3.5 py-2 text-sm font-medium transition-colors",
                active
                  ? "text-foreground"
                  : "text-muted-foreground hover:text-foreground",
              )}
            >
              {active && (
                <motion.span
                  layoutId="anime-sync-weekday-pill"
                  transition={{ type: "spring", stiffness: 460, damping: 36 }}
                  className="absolute inset-0 rounded-xl bg-background shadow-xs ring-1 ring-border/70"
                />
              )}
              <span className="relative">
                {BROADCAST_WEEKDAY_LABELS[weekday]}
              </span>
              <span className="relative text-xs text-muted-foreground tabular-nums">
                {count}
              </span>
            </button>
          );
        })}
      </div>

      <AnimatePresence mode="wait">
        <motion.div
          key={activeWeekday}
          initial={{ opacity: 0, y: 6 }}
          animate={{ opacity: 1, y: 0 }}
          exit={{ opacity: 0, y: -4 }}
          transition={{ duration: 0.2, ease: [0.22, 1, 0.36, 1] }}
          className="space-y-4"
        >
          {currentItems.length === 0 ? (
            <StateView
              icon={<CalendarDays className="size-5" />}
              title={`${BROADCAST_WEEKDAY_LABELS[activeWeekday]}暂无放送`}
            />
          ) : (
            <>
              <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-muted-foreground">
                <span className="tabular-nums">
                  {BROADCAST_WEEKDAY_LABELS[activeWeekday]} · 共{" "}
                  {currentItems.length} 部
                </span>
                {selectableItems.length > 0 && (
                  <Button
                    type="button"
                    variant="ghost"
                    size="sm"
                    className="h-7 px-2.5 text-xs"
                    onClick={() => onBatchSelect(selectableItems, !allSelected)}
                  >
                    {allSelected ? (
                      <CheckSquare className="mr-1.5 size-3.5 text-primary" />
                    ) : (
                      <Square className="mr-1.5 size-3.5" />
                    )}
                    {allSelected ? "取消全选当日" : "全选当日未导入"}
                  </Button>
                )}
              </div>

              <div className="grid gap-3.5 md:grid-cols-2">
                {currentItems.map((item, index) => (
                  <ExternalCandidateCard
                    key={item.externalId}
                    item={item}
                    index={index}
                    selected={selectedIds.has(item.externalId)}
                    onToggleSelect={onToggleSelect}
                    onPreview={onPreview}
                  />
                ))}
              </div>
            </>
          )}
        </motion.div>
      </AnimatePresence>
    </div>
  );
}
