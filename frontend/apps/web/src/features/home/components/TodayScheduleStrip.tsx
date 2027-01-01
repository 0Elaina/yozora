import {
  type AnimeCalendarGroup,
  BROADCAST_WEEKDAY_LABELS,
  BROADCAST_WEEKDAYS,
  type BroadcastWeekday,
} from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import { cn } from "@yozora/ui/lib/utils";
import dayjs from "dayjs";
import { ArrowRight } from "lucide-react";
import { motion } from "motion/react";
import { useState } from "react";
import { Link } from "react-router";
import { AnimeCard, AnimeCardSkeleton } from "@/components/AnimeCard";
import {
  StaggerGrid,
  StaggerItem,
  TabPanelTransition,
  YOZORA_TAB_SPRING,
} from "@/components/MotionPrimitives";

const DAY_INDEX_TO_WEEKDAY: readonly BroadcastWeekday[] = [
  "SUNDAY",
  "MONDAY",
  "TUESDAY",
  "WEDNESDAY",
  "THURSDAY",
  "FRIDAY",
  "SATURDAY",
];

export function getTodayWeekday(): BroadcastWeekday {
  return DAY_INDEX_TO_WEEKDAY[dayjs().day()] ?? "MONDAY";
}

function findNearestScheduledWeekday(
  groups: AnimeCalendarGroup[] | undefined,
  today: BroadcastWeekday,
): BroadcastWeekday {
  if (!groups || groups.length === 0) return today;
  const startIdx = BROADCAST_WEEKDAYS.indexOf(today);
  const byDay = new Map(groups.map((g) => [g.weekday, g.items.length]));
  for (let offset = 0; offset < BROADCAST_WEEKDAYS.length; offset++) {
    const day =
      BROADCAST_WEEKDAYS[(startIdx + offset) % BROADCAST_WEEKDAYS.length];
    if (day && (byDay.get(day) ?? 0) > 0) {
      return day;
    }
  }
  return today;
}

export interface TodayScheduleStripProps {
  groups?: AnimeCalendarGroup[];
  isLoading: boolean;
  isError: boolean;
  onRetry: () => void;
}

/** 首页每日放送条（默认从今天起按周顺延定位最近更新日，支持就地切换星期） */
export function TodayScheduleStrip({
  groups,
  isLoading,
  isError,
  onRetry,
}: TodayScheduleStripProps) {
  const today = getTodayWeekday();
  const [pickedDay, setPickedDay] = useState<BroadcastWeekday | null>(null);
  const selectedDay = pickedDay ?? findNearestScheduledWeekday(groups, today);

  const currentItems =
    groups?.find((g) => g.weekday === selectedDay)?.items ?? [];

  return (
    <section className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div className="flex flex-wrap items-center gap-4">
          <h2 className="font-display text-xl font-semibold tracking-tight">
            新番放送
          </h2>

          <div className="yozora-surface inline-flex flex-wrap items-center rounded-full p-1">
            {BROADCAST_WEEKDAYS.map((day) => {
              const active = selectedDay === day;
              return (
                <button
                  key={day}
                  type="button"
                  onClick={() => setPickedDay(day)}
                  className={cn(
                    "relative rounded-full px-3 py-1 text-xs font-medium transition-colors",
                    active
                      ? "text-primary-foreground"
                      : "text-muted-foreground hover:text-foreground",
                  )}
                >
                  {active && (
                    <motion.span
                      layoutId="home-schedule-day"
                      transition={YOZORA_TAB_SPRING}
                      className="absolute inset-0 rounded-full bg-primary"
                    />
                  )}
                  <span className="relative z-10">
                    {day === today ? "今天" : BROADCAST_WEEKDAY_LABELS[day]}
                  </span>
                </button>
              );
            })}
          </div>
        </div>

        <Link
          to={`/calendar?day=${selectedDay}`}
          className="inline-flex items-center gap-1 text-sm text-muted-foreground transition-colors hover:text-primary"
        >
          完整时间表
          <ArrowRight className="size-4" />
        </Link>
      </div>

      {isLoading ? (
        <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6">
          {Array.from({ length: 6 }, (_, idx) => `cal-sk-${idx}`).map((key) => (
            <AnimeCardSkeleton key={key} />
          ))}
        </div>
      ) : isError ? (
        <div className="yozora-surface flex items-center justify-between rounded-2xl px-5 py-4 text-sm text-muted-foreground">
          <span>放送时间表加载失败</span>
          <Button type="button" variant="outline" size="sm" onClick={onRetry}>
            重试
          </Button>
        </div>
      ) : currentItems.length === 0 ? (
        <div className="yozora-surface rounded-2xl py-10 text-center text-sm text-muted-foreground">
          {BROADCAST_WEEKDAY_LABELS[selectedDay]}暂无连载更新
        </div>
      ) : (
        <TabPanelTransition transitionKey={selectedDay}>
          <StaggerGrid className="grid grid-cols-2 gap-5 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6">
            {currentItems.slice(0, 6).map((anime) => (
              <StaggerItem key={anime.id}>
                <AnimeCard anime={anime} />
              </StaggerItem>
            ))}
          </StaggerGrid>
        </TabPanelTransition>
      )}
    </section>
  );
}
