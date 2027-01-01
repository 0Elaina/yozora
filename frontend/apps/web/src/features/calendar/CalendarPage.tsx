import { useQuery } from "@tanstack/react-query";
import {
  BROADCAST_WEEKDAY_LABELS,
  BROADCAST_WEEKDAYS,
  type BroadcastWeekday,
  getErrorMessage,
} from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import { StateView } from "@yozora/ui/components/state-view";
import { cn } from "@yozora/ui/lib/utils";
import { CalendarDays } from "lucide-react";
import { motion } from "motion/react";
import { useSearchParams } from "react-router";
import { AnimeCard, AnimeCardSkeleton } from "@/components/AnimeCard";
import {
  PageReveal,
  StaggerGrid,
  StaggerItem,
  TabPanelTransition,
  YOZORA_TAB_SPRING,
} from "@/components/MotionPrimitives";
import { getTodayWeekday } from "@/features/home/components/TodayScheduleStrip";
import { webAnimeApi } from "@/lib/client";

type CalendarTab = BroadcastWeekday | "ALL";

function parseCalendarTab(
  raw: string | null,
  fallback: BroadcastWeekday,
): CalendarTab {
  if (raw === "ALL") return "ALL";
  if (raw && BROADCAST_WEEKDAYS.includes(raw as BroadcastWeekday)) {
    return raw as BroadcastWeekday;
  }
  return fallback;
}

/** 用户端新番放送时间表（默认定位今天，支持单日与全周视图） */
export function CalendarPage() {
  const [searchParams, setSearchParams] = useSearchParams();
  const today = getTodayWeekday();
  const selectedTab = parseCalendarTab(searchParams.get("day"), today);

  const calendarQuery = useQuery({
    queryKey: ["web", "calendar"],
    queryFn: () => webAnimeApi.getCalendar(),
    staleTime: 60_000,
  });

  const groups = calendarQuery.isError ? [] : (calendarQuery.data ?? []);
  const countMap = new Map(groups.map((g) => [g.weekday, g.items.length]));
  const visibleGroups =
    selectedTab === "ALL"
      ? groups.filter((g) => g.items.length > 0)
      : groups.filter((g) => g.weekday === selectedTab);

  const handleSelectTab = (tab: CalendarTab) => {
    const next = new URLSearchParams(searchParams);
    if (tab === today) next.delete("day");
    else next.set("day", tab);
    setSearchParams(next);
  };

  return (
    <PageReveal className="space-y-8">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div className="flex items-baseline gap-3">
          <h1 className="font-display text-2xl font-semibold tracking-tight">
            时间表
          </h1>
          <span className="text-xs text-muted-foreground">
            当季连载放送排期
          </span>
        </div>

        <div className="yozora-surface inline-flex flex-wrap items-center rounded-full p-1">
          {BROADCAST_WEEKDAYS.map((day) => {
            const active = selectedTab === day;
            const count = countMap.get(day) ?? 0;
            return (
              <button
                key={day}
                type="button"
                onClick={() => handleSelectTab(day)}
                className={cn(
                  "relative rounded-full px-3.5 py-1.5 text-xs font-medium transition-colors",
                  active
                    ? "text-primary-foreground"
                    : "text-muted-foreground hover:text-foreground",
                )}
              >
                {active && (
                  <motion.span
                    layoutId="calendar-day-tab"
                    transition={YOZORA_TAB_SPRING}
                    className="absolute inset-0 rounded-full bg-primary"
                  />
                )}
                <span className="relative z-10 inline-flex items-center gap-1">
                  {day === today ? "今天" : BROADCAST_WEEKDAY_LABELS[day]}
                  {count > 0 && (
                    <span
                      className={cn(
                        "font-mono text-[10px]",
                        active ? "opacity-85" : "opacity-60",
                      )}
                    >
                      {count}
                    </span>
                  )}
                </span>
              </button>
            );
          })}

          <button
            type="button"
            onClick={() => handleSelectTab("ALL")}
            className={cn(
              "relative rounded-full px-3.5 py-1.5 text-xs font-medium transition-colors",
              selectedTab === "ALL"
                ? "text-primary-foreground"
                : "text-muted-foreground hover:text-foreground",
            )}
          >
            {selectedTab === "ALL" && (
              <motion.span
                layoutId="calendar-day-tab"
                transition={YOZORA_TAB_SPRING}
                className="absolute inset-0 rounded-full bg-primary"
              />
            )}
            <span className="relative z-10">全周</span>
          </button>
        </div>
      </div>

      {calendarQuery.isLoading ? (
        <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6">
          {Array.from({ length: 6 }, (_, idx) => `cal-page-sk-${idx}`).map(
            (key) => (
              <AnimeCardSkeleton key={key} />
            ),
          )}
        </div>
      ) : calendarQuery.isError ? (
        <StateView
          icon={<CalendarDays className="size-5" />}
          title="时间表加载失败"
          description={getErrorMessage(calendarQuery.error)}
          action={
            <Button
              type="button"
              variant="outline"
              className="rounded-full"
              onClick={() => void calendarQuery.refetch()}
            >
              重试
            </Button>
          }
        />
      ) : visibleGroups.length === 0 ||
        visibleGroups.every((g) => g.items.length === 0) ? (
        <StateView
          icon={<CalendarDays className="size-5" />}
          title={
            selectedTab === "ALL"
              ? "暂无连载中的番剧"
              : `${BROADCAST_WEEKDAY_LABELS[selectedTab]}暂无连载更新`
          }
          action={
            selectedTab !== "ALL" ? (
              <Button
                type="button"
                variant="outline"
                className="rounded-full"
                onClick={() => handleSelectTab("ALL")}
              >
                查看全周排期
              </Button>
            ) : undefined
          }
        />
      ) : (
        <TabPanelTransition transitionKey={selectedTab} className="space-y-10">
          {visibleGroups.map((group) => (
            <section key={group.weekday} className="space-y-4">
              {selectedTab === "ALL" && (
                <div className="flex items-center gap-2.5">
                  <span
                    className={cn(
                      "size-2 rounded-full",
                      group.weekday === today
                        ? "bg-primary"
                        : "bg-muted-foreground/40",
                    )}
                  />
                  <h2 className="font-display text-lg font-semibold">
                    {BROADCAST_WEEKDAY_LABELS[group.weekday]}
                    {group.weekday === today ? " · 今天" : ""}
                  </h2>
                  <span className="font-mono text-xs text-muted-foreground">
                    {group.items.length} 部
                  </span>
                </div>
              )}

              <StaggerGrid className="grid grid-cols-2 gap-5 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6">
                {group.items.map((anime) => (
                  <StaggerItem key={anime.id}>
                    <AnimeCard anime={anime} />
                  </StaggerItem>
                ))}
              </StaggerGrid>
            </section>
          ))}
        </TabPanelTransition>
      )}
    </PageReveal>
  );
}
